# Allocation-free HEAD injections

Simple HEAD handlers can retain normal Mixin source code and use `@InlineHead`:

```java
@InlineHead
@Inject(method = "update", at = @At("HEAD"), cancellable = true)
private void skipUpdate(final CallbackInfo ci) {
    if (StellarCoreConfig.PERFORMANCE.example.skipUpdate) {
        ci.cancel();
    }
}
```

The containing Mixin JSON must register
`github.kasuminova.stellarcore.asm.HeadInjectionPlugin` as its `plugin`.
The plugin runs after Mixin has validated targets and applied refmap/shadow mappings.
It inlines the handler at the injected call site, removes CallbackInfo construction
and cancellation calls, and uses local variables for cancellation and return state.
Mixin then computes stack frames for the finished class.

The existing early/late config loader, mod checks, client/server lists and compatibility
conditions still determine whether the injection is installed. Configuration reads
inside a handler remain runtime reads, so options that support live changes retain
that behavior. No second set of ASM configuration flags is needed.

Handlers must be private or static and inject at a single HEAD location. A callback
may only be used directly for `cancel()` or `setReturnValue(...)`. Passing it to a
helper, inspecting it, capturing locals, constructors and combined HEAD/RETURN
injections are unsupported. Unmarked injections are unchanged. Unexpected bytecode
shapes reject the optimization before committing any target edits.

An ordinary handler `return` resumes the target. Cancellation is checked only after
the handler finishes: statements after `cancel()`/`setReturnValue(...)`, catch/finally
blocks, and repeated return-value assignments retain their original order. Argument
copies prevent assignments in an inlined handler from changing target parameters.
Primitive null returns retain CallbackInfoReturnable's zero/false defaults.

The regression suite checks all marked production handlers and their JSON plugin
registration. It also compares optimized and ordinary Mixin output in isolated JVMs,
including multiple HEAD handlers and disabled configurations.
