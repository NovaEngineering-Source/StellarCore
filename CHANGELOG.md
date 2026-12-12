# 1.6.12

- Replace selected Mixin callbacks with direct ASM injections to reduce unnecessary temporary object allocations.
- Fix model loading warnings not being suppressed by `ShutUpModelLoader`. (#75)
- Fix GeckoLib animation tracking compatibility with SauriaLib's opacity animation state. (#74)
