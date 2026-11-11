package dev.kizuna.structureplacer.server;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.kizuna.structureplacer.server.catalog.TemplateCatalog;
import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.server.job.JobReport;
import dev.kizuna.structureplacer.server.job.PlacementJob;
import dev.kizuna.structureplacer.server.job.SurveyBuilder;
import dev.kizuna.structureplacer.server.stock.NearbyContainers;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.StockScanner;
import dev.kizuna.structureplacer.server.stock.Supply;
import dev.kizuna.structureplacer.server.stock.Tier;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.net.MaterialRow;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import dev.kizuna.structureplacer.shared.net.SurveyCounts;
import dev.kizuna.structureplacer.shared.net.SurveyPayload;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.TemplateRotationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;

/**
 * `/placer` 命令（规格 §10）。只用固定子命令和带补全的参数：结构 ID 补全取原版模板列表，
 * 坐标和朝向用原版参数类型。`<pos>` 是锚点（结构底面中心落在这一格），和右键一个意思。
 */
public final class PlacerCommands {
    private static final String TEMPLATE = "template";
    private static final String POS = "pos";
    private static final String ROTATION = "rotation";
    private static final SuggestionProvider<CommandSourceStack> TEMPLATES = (context, builder) ->
            SharedSuggestionProvider.suggestResource(
                    context.getSource().getServer().getStructureManager().listTemplates(), builder);

    private PlacerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("placer");
        root.then(Commands.literal("select").then(template().executes(PlacerCommands::select)));
        root.then(placement("survey", PlacerCommands::survey));
        root.then(placement("start", PlacerCommands::start));
        root.then(Commands.literal("cancel").executes(PlacerCommands::cancel));
        root.then(Commands.literal("status").executes(PlacerCommands::status));
        root.then(Commands.literal("report").executes(PlacerCommands::report));
        LiteralArgumentBuilder<CommandSourceStack> sources = Commands.literal("sources");
        sources.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        root.then(sources.executes(PlacerCommands::sources));
        dispatcher.register(root);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> template() {
        return Commands.argument(TEMPLATE, IdentifierArgument.id()).suggests(TEMPLATES);
    }

    /** `<template> <pos> <rotation> <exact|stone>`，要 2 级权限。 */
    private static LiteralArgumentBuilder<CommandSourceStack> placement(String name, PlacementCommand command) {
        RequiredArgumentBuilder<CommandSourceStack, Rotation> rotation =
                Commands.argument(ROTATION, TemplateRotationArgument.templateRotation());
        for (MatchMode mode : MatchMode.values()) {
            rotation.then(Commands.literal(mode.getSerializedName()).executes(context -> command.run(context, mode)));
        }
        RequiredArgumentBuilder<CommandSourceStack, Coordinates> pos =
                Commands.argument(POS, BlockPosArgument.blockPos());
        pos.then(rotation);
        RequiredArgumentBuilder<CommandSourceStack, Identifier> template = template();
        template.then(pos);
        LiteralArgumentBuilder<CommandSourceStack> literal = Commands.literal(name);
        literal.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        literal.then(template);
        return literal;
    }

    private static int select(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Identifier id = IdentifierArgument.getId(context, TEMPLATE);
        if (context.getSource().getServer().getStructureManager().get(id).isEmpty()) {
            return fail(context, Component.translatable("structure_placer.error.unknown_template", id.toString()));
        }
        Optional<ItemStack> blueprint = heldBlueprint(player);
        if (blueprint.isEmpty()) {
            return fail(context, Component.translatable("structure_placer.error.no_blueprint"));
        }
        ItemStack stack = blueprint.get();
        stack.set(PlacerItems.BLUEPRINT_DATA, PlacerItems.blueprint(stack).withTemplate(id));
        return succeed(context, Component.translatable("structure_placer.command.selected", id.toString()));
    }

    private static Optional<ItemStack> heldBlueprint(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (PlacerItems.isBlueprint(stack)) {
                return Optional.of(stack);
            }
        }
        return Optional.empty();
    }

    private static int survey(CommandContext<CommandSourceStack> context, MatchMode mode)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        PlacementRequest request = request(context, mode);
        return switch (RequestCheck.check(player, request, RequestCheck.Origin.COMMAND)) {
            case RequestCheck.Valid valid -> printSurvey(context, SurveyBuilder.build(player, valid.request(),
                    valid.template()));
            case RequestCheck.Invalid invalid -> fail(context, invalid.reason());
        };
    }

    private static int start(CommandContext<CommandSourceStack> context, MatchMode mode)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        PlacementRequest request = request(context, mode);
        return switch (RequestCheck.check(player, request, RequestCheck.Origin.COMMAND)) {
            case RequestCheck.Valid valid -> started(context, JobManager.start(player, valid.request(),
                    valid.template(), Optional.empty()), valid.request());
            case RequestCheck.Invalid invalid -> fail(context, invalid.reason());
        };
    }

    private static int started(CommandContext<CommandSourceStack> context, Optional<Component> problem,
                               PlacementRequest request) {
        if (problem.isPresent()) {
            return fail(context, problem.get());
        }
        return succeed(context, Component.translatable("structure_placer.command.started",
                request.template().toString(), PlacerText.pos(request.anchor())));
    }

    private static PlacementRequest request(CommandContext<CommandSourceStack> context, MatchMode mode)
            throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, TEMPLATE);
        BlockPos anchor = BlockPosArgument.getLoadedBlockPos(context, POS);
        Rotation rotation = TemplateRotationArgument.getRotation(context, ROTATION);
        return new PlacementRequest(id, anchor, rotation, mode, /* nearby */ true);
    }

    private static int printSurvey(CommandContext<CommandSourceStack> context, SurveyPayload survey) {
        // 确认页的文字版：每行材料、格数统计和备注。
        PlacementRequest request = survey.request();
        CommandSourceStack source = context.getSource();
        tell(source, Component.translatable("structure_placer.command.survey_title", request.template().toString(),
                PlacerText.pos(request.anchor()), PlacerText.rotation(request.rotation()),
                PlacerText.mode(request.mode())));
        for (MaterialRow row : survey.rows()) {
            tell(source, rowLine(row));
        }
        SurveyCounts counts = survey.counts();
        tell(source, Component.translatable("structure_placer.command.survey_counts", counts.total(), counts.placed(),
                counts.placeable(), counts.blocked(), counts.unexpected()));
        for (Component note : survey.notes()) {
            tell(source, note);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static Component rowLine(MaterialRow row) {
        MutableComponent sources = Component.empty();
        for (Component part : row.sources()) {
            if (!sources.getSiblings().isEmpty()) {
                sources.append(Component.translatable("structure_placer.list.separator"));
            }
            sources.append(part);
        }
        MutableComponent line = Component.translatable("structure_placer.command.survey_row", row.name(),
                row.needed(), row.available(), row.allocated(), sources);
        if (row.missing() > 0) {
            line.append(Component.translatable("structure_placer.command.survey_missing", row.missing()));
            line.withStyle(ChatFormatting.RED);
        }
        return line;
    }

    private static int cancel(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (!JobManager.cancel(context.getSource().getPlayerOrException())) {
            return fail(context, Component.translatable("structure_placer.error.no_job"));
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Optional<PlacementJob> job = JobManager.job(context.getSource().getPlayerOrException());
        if (job.isEmpty()) {
            return fail(context, Component.translatable("structure_placer.error.no_job"));
        }
        ProgressPayload progress = job.get().progress();
        MutableComponent line = Component.translatable("structure_placer.command.status",
                progress.template().toString(), progress.done(), progress.total());
        progress.pause().ifPresent(pause -> line.append(" · ").append(pause));
        return succeed(context, line);
    }

    private static int report(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Optional<JobReport> report = JobManager.lastReport(context.getSource().getPlayerOrException());
        if (report.isEmpty()) {
            return fail(context, Component.translatable("structure_placer.error.no_report"));
        }
        report.get().full().forEach(line -> tell(context.getSource(), line));
        return Command.SINGLE_SUCCESS;
    }

    private static int sources(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        // 列出扣料扫描看到的东西：每层几种、共多少个，附近容器以及为什么被跳过。
        ServerPlayer player = context.getSource().getPlayerOrException();
        Stock stock = StockScanner.scan(player, PlacerConfig.current().nearbyRadius());
        Map<Tier, Set<Item>> kinds = new EnumMap<>(Tier.class);
        Map<Tier, Integer> counts = new EnumMap<>(Tier.class);
        for (Supply supply : stock.supplies()) {
            kinds.computeIfAbsent(supply.tier(), tier -> new HashSet<>()).add(supply.stack().getItem());
            counts.merge(supply.tier(), Supply.units(supply.stack()), Integer::sum);
        }
        CommandSourceStack source = context.getSource();
        for (Tier tier : Tier.values()) {
            int kindCount = kinds.getOrDefault(tier, Set.of()).size();
            tell(source, Component.translatable("structure_placer.command.sources_tier",
                    Component.translatable(tier.translationKey()), kindCount, counts.getOrDefault(tier, 0)));
        }
        for (NearbyContainers.Found found : stock.containers()) {
            tell(source, Component.translatable("structure_placer.command.sources_container",
                    found.container().getName(), PlacerText.pos(found.pos()),
                    Component.translatable(found.status().translationKey())));
        }
        List<Component> problems = stock.problems();
        problems.forEach(problem -> tell(source, problem));
        return Command.SINGLE_SUCCESS;
    }

    private static void tell(CommandSourceStack source, Component line) {
        source.sendSuccess(() -> line, /* broadcastToAdmins */ false);
    }

    private static int succeed(CommandContext<CommandSourceStack> context, Component message) {
        tell(context.getSource(), PlacerText.prefixed(message));
        return Command.SINGLE_SUCCESS;
    }

    private static int fail(CommandContext<CommandSourceStack> context, Component message) {
        context.getSource().sendFailure(PlacerText.prefixed(message));
        return 0;
    }

    @FunctionalInterface
    private interface PlacementCommand {
        int run(CommandContext<CommandSourceStack> context, MatchMode mode) throws CommandSyntaxException;
    }
}
