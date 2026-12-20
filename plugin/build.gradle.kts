paper {
    name = "ServiceIO"
    main = "net.thenextlvl.service.plugin.ServicePlugin"
    description = "A Vault replacement, providing services for various plugins"
    bootstrapper = "net.thenextlvl.service.plugin.ServiceBootstrapper"
    author = "NonSwag"
    apiVersion = "1.21"
    foliaSupported = true
    load = BukkitPluginDescription.PluginLoadOrder.STARTUP

    website = "https://thenextlvl.net"
    provides = listOf("Vault", "VaultUnlocked")

    serverDependencies {
        register("Citizens") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("DecentHolograms") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("FancyHolograms") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("FancyNpcs") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("GroupManager") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("LuckPerms") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
        register("PlaceholderAPI") {
            load = PaperPluginDescription.RelativeLoadOrder.AFTER
            required = false
        }
    }

    permissions {
        register("vault.admin") {
            description = "Backwards compatibility for Vault permission"
            default = BukkitPluginDescription.Permission.Default.OP
            children = listOf("service.admin")
        }
        register("service.admin") {
            description = "Grants access to all /services commands"
            default = BukkitPluginDescription.Permission.Default.OP
            children = listOf("service.info", "service.convert")
        }
        register("service.info") {
            description = "Grants access to /service info"
            default = BukkitPluginDescription.Permission.Default.OP
            children = listOf("service.command")
        }
        register("service.convert") {
            description = "Grants access to /service convert"
            default = BukkitPluginDescription.Permission.Default.OP
            children = listOf("service.command")
        }
    }
}
