package cn.kafei.mouse.mixin;

import cn.kafei.mouse.InputIsolationService;
import cn.kafei.mouse.NativeCharFilter;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
    // 屏蔽游戏内原生键盘输入，只保留 Raw Input IPC 注入的选中设备输入。
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void mouse$blockNativeKeyboard(long windowPointer, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (InputIsolationService.isInjectedKeyboardEvent()) {
            return;
        }
        if (InputIsolationService.shouldBlockKeyboard(windowPointer, key)) {
            ci.cancel();
        }
    }

    // 屏蔽原生字符事件：原版从 CHAR 回调往聊天框/搜索框输入文字，不屏蔽的话
    // 第二块键盘的字母会打进第一个客户端的输入框。被拦截的字符交给
    // NativeCharFilter 缓存一帧后按设备归属重放或丢弃。
    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void mouse$filterNativeCharTyped(long windowPointer, int codePoint, int modifiers, CallbackInfo ci) {
        if (NativeCharFilter.allowNativeChar(windowPointer, codePoint)) {
            return;
        }
        NativeCharFilter.queuePending(codePoint);
        ci.cancel();
    }
}
