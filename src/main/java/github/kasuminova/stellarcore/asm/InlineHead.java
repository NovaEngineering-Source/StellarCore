package github.kasuminova.stellarcore.asm;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Inline a private/static, single HEAD injector after Mixin has remapped and applied it.
 * Keep {@code @Inject} for its refmap, target validation and existing config/mod gates.
 * CallbackInfo is only a source-level template: the plugin replaces its allocation,
 * cancel/setReturnValue calls and cancellation test with bytecode and local variables.
 * Handler returns still continue the target; cancellation takes effect after the entire
 * handler completes, including side effects and finally blocks. Do not pass the callback
 * to another method, capture locals, or combine HEAD with other injection points.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface InlineHead {
}
