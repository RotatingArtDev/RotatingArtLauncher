package org.libsdl.app;

import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.InputDevice;

import com.app.ralaunch.config.AppConfig;

// RAL: Dual-channel joystick rumble is independent of SDL's standard haptic effects.
final class RALControllerRumble {
    private RALControllerRumble() {}

    static boolean isSupported(InputDevice device) {
        return Build.VERSION.SDK_INT >= 31 && device.getVibratorManager().getVibratorIds().length > 0;
    }

    static void rumble(int deviceId, float low, float high, int length) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }

        VibratorManager manager;
        if (deviceId == VirtualXboxController.VIRTUAL_DEVICE_ID) {
            if (!AppConfig.INSTANCE.getC().getVirtualControllerVibrationEnabled()) {
                return;
            }
            float intensity = AppConfig.INSTANCE.getC().getVirtualControllerVibrationIntensity();
            low *= intensity;
            high *= intensity;
            manager = SDL.getContext().getSystemService(VibratorManager.class);
        } else {
            InputDevice device = InputDevice.getDevice(deviceId);
            if (device == null) {
                return;
            }
            manager = device.getVibratorManager();
        }
        if (manager == null) {
            return;
        }

        int[] ids = manager.getVibratorIds();
        if (ids.length >= 2) {
            vibrate(manager.getVibrator(ids[0]), low, length);
            vibrate(manager.getVibrator(ids[1]), high, length);
        } else if (ids.length == 1) {
            vibrate(manager.getVibrator(ids[0]), low * 0.6f + high * 0.4f, length);
        }
    }

    private static void vibrate(Vibrator vibrator, float intensity, int length) {
        int amplitude = Math.min(255, Math.round(intensity * 255));
        if (amplitude < 1) {
            vibrator.cancel();
            return;
        }
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(length, amplitude));
        } catch (Exception ignored) {
            // Match SDL's fallback to default amplitude.
            vibrator.vibrate(length);
        }
    }
}
