package dev.kizuna.structureplacer.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** 结构名的语言键怎么拼、没有译名时退回什么。别的模组照这个键在自己的语言文件里起名。 */
final class PlacerTextTest {
    @Test
    void structureKeyIsNamespaceAndPathWithSlashesAsDots() {
        assertEquals("structure.meridian_brewing.potion-lv1",
                PlacerText.structureKey(Identifier.parse("meridian_brewing:potion-lv1")));
        assertEquals("structure.minecraft.village.plains.houses.plains_small_house_1",
                PlacerText.structureKey(Identifier.parse("minecraft:village/plains/houses/plains_small_house_1")));
    }

    @Test
    void structureNameFallsBackToTheId() {
        Identifier id = Identifier.parse("meridian_brewing:potion-lv2");
        var name = (TranslatableContents) PlacerText.structure(id).getContents();
        assertEquals("structure.meridian_brewing.potion-lv2", name.getKey());
        assertEquals("meridian_brewing:potion-lv2", name.getFallback());
        // 没装语言文件时显示的就是 ID 原文。
        assertEquals("meridian_brewing:potion-lv2", PlacerText.structure(id).getString());
    }
}
