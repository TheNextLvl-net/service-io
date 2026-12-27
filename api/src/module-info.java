import org.jspecify.annotations.NullMarked;

@NullMarked
module net.thenextlvl.services {
    exports net.thenextlvl.service.action;
    exports net.thenextlvl.service.blocklog.feature;
    exports net.thenextlvl.service.blocklog;
    exports net.thenextlvl.service.character.event;
    exports net.thenextlvl.service.character.feature;
    exports net.thenextlvl.service.character;
    exports net.thenextlvl.service.economy.bank.feature;
    exports net.thenextlvl.service.economy.bank;
    exports net.thenextlvl.service.economy.currency;
    exports net.thenextlvl.service.economy.feature;
    exports net.thenextlvl.service.economy;
    exports net.thenextlvl.service.feature;
    exports net.thenextlvl.service.hologram.action;
    exports net.thenextlvl.service.hologram.feature;
    exports net.thenextlvl.service.hologram.line;
    exports net.thenextlvl.service.hologram;
    exports net.thenextlvl.service.permission.feature;
    exports net.thenextlvl.service.permission;
    exports net.thenextlvl.service.placeholder;
    exports net.thenextlvl.service.protection.feature;
    exports net.thenextlvl.service.protection;
    exports net.thenextlvl.service;

    requires transitive net.thenextlvl.diagnostics;
    requires transitive net.thenextlvl.effect;

    requires com.google.common;
    requires java.logging;
    requires net.kyori.adventure.api;
    requires net.kyori.adventure.key;
    requires net.kyori.adventure.text.minimessage;
    requires net.kyori.adventure.text.serializer.legacy;
    requires org.joml;
    requires paper.api;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
