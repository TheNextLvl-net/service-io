# Roadmap to ServiceIO 3.0.0

Sorted by priority, highest first.

- [ ] Remove 3.0.0 from `maven-metadata.xml` on repo.thenextlvl.net; it is listed as `latest` and `release`, but its
      files were removed, so `3.0.0-rc.N` sorts below a version that returns 404
- [ ] Rewrite the ServiceIO support of TheNextLvl Holograms for the new hologram API, release it and pin it in the
      integrity check
- [ ] Run the integrity check on every published Minecraft version (1.21.3 to 26.4.1), or narrow the published range
- [ ] Get DecentHolograms tested on a version where it enables, or stop listing it as supported where it does not
- [ ] Decide whether the API tells callers that a permission change is transient (SuperPerms)
- [ ] Wrap and provide `ChatUnlocked` and `PermissionUnlocked`
- [ ] Write proper documentation for v3
- [ ] Run the integrity check in CI
- [ ] Report the stale meta of LuckPerms' Vault chat upstream
- [ ] Leave rc mode with `jpm changeset pre exit` and release 3.0.0
