# diagnostics

## 3.0.0-rc.2

## 3.0.0-rc.1

### Major Changes

- Effects moved to the library [effect4j](https://github.com/NonSwag/effect4j): import `dev.nonswag.effect` instead of `net.thenextlvl.effect`. `PaperEffects` stays in `effect-paper`

## 3.0.0-rc.0

### Major Changes

- Move `/service test` into a plugin of its own
  
  - ServiceIO-Diagnostics tests the installed providers with `/service-test`. Server owners do not need it, it is for authors of providers and for bug reports
  - ServiceIO itself has no `/service test` anymore, which makes it smaller
