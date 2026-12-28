# Roadmap to ServiceIO 3.0.0

Sorted by priority, highest first.

- [ ] Publish `dev.nonswag:effect4j` and depend on the published version instead of a commit; no module that uses it can be
      released before
- [ ] Remove 3.0.0 from `maven-metadata.xml` on repo.thenextlvl.net; it is listed as `latest` and `release`, but its
      files were removed, so `3.0.0-rc.N` sorts below a version that returns 404
- [ ] Release TheNextLvl Holograms with its support for the new hologram API, once `3.0.0-rc.0` is published, and pin it
      in the integrity check
- [ ] Make TheNextLvl Protect provide the protection API
- [ ] Run the integrity check on every published Minecraft version (1.21.3 to 26.4.1), or narrow the published range
- [ ] Get DecentHolograms tested on a version where it enables, or stop listing it as supported where it does not
- [ ] Decide whether the API tells callers that a permission change is transient (SuperPerms)
- [ ] Wrap and provide `ChatUnlocked` and `PermissionUnlocked`
- [ ] Write proper documentation for v3
- [ ] Run the integrity check in CI
- [ ] Report the stale meta of LuckPerms' Vault chat upstream
- [ ] Leave rc mode with `jpm changeset pre exit` and release 3.0.0
