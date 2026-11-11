package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.CatalogFilter;
import dev.kizuna.structureplacer.shared.net.CatalogPayload;
import dev.kizuna.structureplacer.shared.net.CatalogRequestPayload;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import dev.kizuna.structureplacer.shared.net.TemplateRequestPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;

/**
 * 客户端从服务端拿到的东西：结构列表、结构内容和放置进度。都只在客户端主线程上读写，断开连接时清空。
 * 结构内容按需要一次；服务端对超过方块上限的结构不回内容，这时一直停在「已请求」。
 */
public final class ClientState {
    private static final Map<Identifier, TemplateView> TEMPLATES = new HashMap<>();
    private static final Set<Identifier> REQUESTED = new HashSet<>();
    private static Optional<CatalogPayload> catalog = Optional.empty();
    private static Optional<ProgressPayload> progress = Optional.empty();

    private ClientState() {}

    /** 有缓存就返回；没有就向服务端要一次，之后到货。 */
    public static Optional<TemplateView> template(Identifier id) {
        TemplateView view = TEMPLATES.get(id);
        if (view == null && REQUESTED.add(id)) {
            ClientPlayNetworking.send(new TemplateRequestPayload(id));
        }
        return Optional.ofNullable(view);
    }

    public static void accept(TemplateView view) {
        TEMPLATES.put(view.id(), view);
    }

    /** 结构文件可能被重新保存过：丢掉缓存，下次用到时重新要。 */
    public static void forgetTemplate(Identifier id) {
        TEMPLATES.remove(id);
        REQUESTED.remove(id);
    }

    public static void forgetTemplates() {
        TEMPLATES.clear();
        REQUESTED.clear();
    }

    public static void requestCatalog(CatalogFilter filter) {
        ClientPlayNetworking.send(new CatalogRequestPayload(filter));
    }

    public static Optional<CatalogPayload> catalog() {
        return catalog;
    }

    public static void accept(CatalogPayload payload) {
        catalog = Optional.of(payload);
    }

    /** 进行中的放置；任务结束的消息到达后为空。 */
    public static Optional<ProgressPayload> progress() {
        return progress;
    }

    public static void accept(ProgressPayload payload) {
        progress = Optional.of(payload).filter(ProgressPayload::active);
    }

    public static void clear() {
        forgetTemplates();
        catalog = Optional.empty();
        progress = Optional.empty();
    }
}
