import org.jspecify.annotations.NullMarked;

@NullMarked
module net.thenextlvl.services.plugin {
    requires brigadier;
    requires bstats.base;
    requires bstats.bukkit;
    requires com.google.common;
    requires dev.faststats.bukkit;
    requires dev.faststats;
    requires net.kyori.adventure.key;
    requires net.kyori.adventure.text.logger.slf4j;
    requires net.kyori.adventure.text.minimessage;
    requires net.kyori.adventure.text.serializer.plain;
    requires net.thenextlvl.effect.paper;
    requires net.thenextlvl.i18n;
    requires net.thenextlvl.services;
    requires net.thenextlvl.vault;
    requires net.thenextlvl.version.modrinth.paper;
    requires net.thenextlvl.version;
    requires org.joml;
    requires paper.api;
    requires placeholderapi;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
