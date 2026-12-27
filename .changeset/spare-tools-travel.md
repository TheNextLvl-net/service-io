---
"plugin": major
"api": major
"diagnostics": major
"diagnostics-plugin": major
---

Move `/service test` into a plugin of its own

- ServiceIO-Diagnostics tests the installed providers with `/service-test`. Server owners do not need it, it is for authors of providers and for bug reports
- ServiceIO itself has no `/service test` anymore, which makes it smaller
