package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryPermissions;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionConverterTest {
    private final World nether = Fakes.world("nether");
    private final OfflinePlayer alice = Fakes.player("Alice");
    private final Plugin plugin = Fakes.plugin("Test", Fakes.server(List.of(nether), alice));
    private final MemoryPermissions source = new MemoryPermissions(plugin);
    private final MemoryPermissions target = new MemoryPermissions(plugin);

    @Test
    void copiesGroupsAndUsersWithTheirWorlds() {
        final var vip = source.getGroup("vip");
        await(source.createGroup(vip));
        await(source.createGroup(source.getGroup("member")));
        await(vip.require(Prefixes.class).setPrefix("[VIP] "));
        await(vip.setPermission("fly", false));
        await(vip.require(Inheritance.class).addParent("member"));
        final var user = source.getUser(alice);
        await(user.require(GroupMember.class).addGroup("vip"));
        await(user.addPermission("home"));
        await(user.in(nether).addPermission("portal"));

        final var report = convert(target);
        assertEquals(List.of(), report.warnings());
        assertEquals(List.of(), report.failures());

        final var converted = target.getUser(alice);
        assertEquals(Map.of("home", true), await(converted.getPermissions()));
        assertEquals(Map.of("portal", true), await(converted.in(nether).getPermissions()));
        assertEquals(Set.of("vip"), await(converted.require(GroupMember.class).getGroups()));
        assertEquals(Map.of("fly", false), await(target.getGroup("vip").getPermissions()));
        assertEquals(Set.of("member"), await(target.getGroup("vip").require(Inheritance.class).getParents()));
        assertEquals(Optional.of("[VIP] "), await(converted.require(Prefixes.class).getPrefix()));

        await(target.getGroup("vip").require(Prefixes.class).setPrefix(null));
        assertEquals(Optional.empty(), await(converted.require(Prefixes.class).getPrefix()), "the user got a copy of the prefix of the group");
    }

    @Test
    void writesNothingIfTheTargetHasNoGroups() {
        await(source.createGroup(source.getGroup("vip")));
        await(source.getUser(alice).addPermission("home"));
        final var groupless = Fakes.fake(PermissionController.class, "Groupless", Map.of("getUser", arguments -> target.getUser(alice)));
        assertEquals(1, convert(groupless).blockers().size());
        assertTrue(await(target.getUser(alice).getPermissions()).isEmpty());
        assertFalse(groupless.hasFeature(Groups.class));
    }

    private ConversionReport convert(final PermissionController to) {
        final var converter = new PermissionConverter(plugin, source, to);
        await(converter.convert());
        return converter.report();
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
