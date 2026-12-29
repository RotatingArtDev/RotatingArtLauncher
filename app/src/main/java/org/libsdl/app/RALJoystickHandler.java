package org.libsdl.app;

import android.content.Context;
import android.os.Vibrator;

import com.app.ralaunch.config.AppConfig;

import java.util.ArrayList;

import static org.libsdl.app.VirtualXboxController.VIRTUAL_DEVICE_ID;

// RAL: Keep the virtual pad out of SDL's physical device list so polling cannot remove it.
final class RALJoystickHandler extends SDLJoystickHandler_API19 implements VirtualXboxController.ControllerEventListener {
    private final VirtualXboxController controller = new VirtualXboxController();
    private final SDLJoystick virtualJoystick = new SDLJoystick();
    private boolean registered;

    RALJoystickHandler() {
        virtualJoystick.device_id = VIRTUAL_DEVICE_ID;
        virtualJoystick.name = VirtualXboxController.CONTROLLER_NAME;
        virtualJoystick.desc = VirtualXboxController.CONTROLLER_DESC;
        virtualJoystick.axes = new ArrayList<>();
        virtualJoystick.hats = new ArrayList<>();
        controller.setEventListener(this);
    }

    VirtualXboxController getController() {
        return controller;
    }

    @Override
    protected SDLJoystick getJoystick(int deviceId) {
        return deviceId == VIRTUAL_DEVICE_ID ? virtualJoystick : super.getJoystick(deviceId);
    }

    @Override
    public void pollInputDevices() {
        // Some games only recognize the first controller registered with SDL.
        if (!registered && virtualControllerFirst()) {
            registerController();
        }
        super.pollInputDevices();
        if (!registered) {
            registerController();
        }
    }

    private boolean virtualControllerFirst() {
        try {
            return AppConfig.INSTANCE.getC().getVirtualControllerAsFirst();
        } catch (Exception ignored) {
            // Default to physical controllers first if configuration is unavailable.
            return false;
        }
    }

    private void registerController() {
        registered = true;
        Vibrator vibrator = (Vibrator) SDL.getContext().getSystemService(Context.VIBRATOR_SERVICE);
        SDLControllerManager.nativeAddJoystick(VIRTUAL_DEVICE_ID, virtualJoystick.name, virtualJoystick.desc,
                VirtualXboxController.XBOX_VENDOR_ID, VirtualXboxController.XBOX_PRODUCT_ID, false,
                controller.getButtonMask(), VirtualXboxController.NUM_AXES, controller.getAxisMask(),
                0, 0, vibrator != null && vibrator.hasVibrator());
    }

    @Override
    public void onAxisChanged(int axis, float value) {
        SDLControllerManager.onNativeJoy(VIRTUAL_DEVICE_ID, axis, value);
    }

    @Override
    public void onButtonChanged(int button, boolean pressed) {
        int keycode = VirtualXboxController.mapButtonToKeycode(button);
        if (keycode == -1) {
            return;
        }
        if (pressed) {
            SDLControllerManager.onNativePadDown(VIRTUAL_DEVICE_ID, keycode);
        } else {
            SDLControllerManager.onNativePadUp(VIRTUAL_DEVICE_ID, keycode);
        }
    }
}
