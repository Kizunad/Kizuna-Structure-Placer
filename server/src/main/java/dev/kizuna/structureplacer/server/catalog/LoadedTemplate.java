package dev.kizuna.structureplacer.server.catalog;

import dev.kizuna.structureplacer.shared.TemplateView;

/** 读出来的结构，以及结构里记录的实体个数（第一版不放实体，只在确认页提一句）。 */
public record LoadedTemplate(TemplateView view, int entities) {}
