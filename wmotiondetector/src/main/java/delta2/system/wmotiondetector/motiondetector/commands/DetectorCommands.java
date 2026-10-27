package delta2.system.wmotiondetector.motiondetector.commands;

import android.content.Context;

import delta2.system.common.Helper;
import delta2.system.common.commands.CommandBus;
import delta2.system.wmotiondetector.R;
import delta2.system.wmotiondetector.Module;
import delta2.system.wmotiondetector.motiondetector.Common.RawPicture;
import delta2.system.wmotiondetector.motiondetector.Detector.CamearaProps;
import delta2.system.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;
import delta2.system.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Remote commands for the detector.
 *
 * Command texts are the same ones the previous generation used, so a user who
 * knows "set delta 12" does not have to relearn anything:
 *
 *   start | stop | turn | info
 *   get delta | set delta <n>
 *   get camera | set camera <n>
 *   get size   | set size <n>
 *   get angle  | set angle <n>
 *   photo
 *
 * Detection on/off only flips IS_ACTIVE: the module and its settings stay
 * alive, exactly as the local settings screen does.
 */
public class DetectorCommands implements CommandBus.Handler {

    private final Context context;

    public DetectorCommands(Context c) {
        context = c;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        if (command.isEmpty()) return false;

        if ("start".equals(command)) {
            PreferencesHelper.SetIsActive(true);
            reply(responder, stateText());
            return true;
        }
        if ("stop".equals(command)) {
            PreferencesHelper.SetIsActive(false);
            reply(responder, stateText());
            return true;
        }
        if ("turn".equals(command)) {
            PreferencesHelper.SetIsActive(!PreferencesHelper.GetIsActive());
            reply(responder, stateText());
            return true;
        }
        if ("info".equals(command)) {
            reply(responder, info());
            return true;
        }

        if ("get delta".equals(command)) {
            reply(responder, "delta = " + PreferencesHelper.getDelta());
            return true;
        }
        if (command.startsWith("set delta ")) {
            Integer value = parseInt(command.substring("set delta ".length()));
            if (value == null) return replyInvalid(responder, "set delta <number>");
            PreferencesHelper.setDelta(value);
            reply(responder, "delta = " + PreferencesHelper.getDelta());
            return true;
        }

        if ("get camera".equals(command)) {
            reply(responder, "camera = " + PreferencesHelper.getCameraIdx());
            return true;
        }
        if (command.startsWith("set camera ")) {
            Integer value = parseInt(command.substring("set camera ".length()));
            if (value == null) return replyInvalid(responder, "set camera <index>");
            PreferencesHelper.setCameraIdx(Math.max(0, value));
            MediatorMD.OnCommandExcecuted("set camera");
            reply(responder, "camera = " + PreferencesHelper.getCameraIdx());
            return true;
        }

        if ("get size".equals(command)) {
            reply(responder, "size = " + PreferencesHelper.getCameraSizeIdx());
            return true;
        }
        if (command.startsWith("set size ")) {
            Integer value = parseInt(command.substring("set size ".length()));
            if (value == null) return replyInvalid(responder, "set size <index>");
            PreferencesHelper.setCameraSizeIdx(Math.max(0, value));
            MediatorMD.OnCommandExcecuted("set size");
            reply(responder, "size = " + PreferencesHelper.getCameraSizeIdx());
            return true;
        }

        if ("get angle".equals(command)) {
            reply(responder, "angle = " + PreferencesHelper.getCameraAngleIdx());
            return true;
        }
        if (command.startsWith("set angle ")) {
            Integer value = parseInt(command.substring("set angle ".length()));
            if (value == null) return replyInvalid(responder, "set angle <0|1|2|3>");
            PreferencesHelper.setCameraAngleIdx(clamp(value, 0, 3));
            reply(responder, "angle = " + PreferencesHelper.getCameraAngleIdx());
            return true;
        }

        if ("photo".equals(command)) {
            sendPhoto(responder);
            return true;
        }

        return false;
    }

    private boolean replyInvalid(CommandBus.Responder responder, String usage) {
        reply(responder, "usage: " + usage);
        return true;
    }

    private void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }

    private String stateText() {
        return "detection: " + context.getString(PreferencesHelper.GetIsActive()
                ? R.string.wmd_state_running
                : R.string.wmd_state_stopped);
    }

    private String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(Helper.GetMessageHeader(context.getString(R.string.wmd_module_name), Module._MODULE_CODE));
        sb.append("\n\n").append(stateText());
        sb.append("\ndelta = ").append(PreferencesHelper.getDelta());
        sb.append("\ncamera = ").append(cameraValue());
        sb.append("\nsize = ").append(sizeValue());
        sb.append("\nangle = ").append(PreferencesHelper.getCameraAngleIdx());
        return sb.toString();
    }

    private String cameraValue() {
        CamearaProps props = MediatorMD.GetCameraProps("camera");
        return describe(props, String.valueOf(PreferencesHelper.getCameraIdx()));
    }

    private String sizeValue() {
        CamearaProps props = MediatorMD.GetCameraProps("size");
        return describe(props, String.valueOf(PreferencesHelper.getCameraSizeIdx()));
    }

    private String describe(CamearaProps props, String fallback) {
        try {
            if (props != null && props.values != null && !props.values.isEmpty()) {
                int current = clamp(props.current, 0, props.values.size() - 1);
                return props.current + " (" + props.values.get(current) + ")";
            }
        } catch (Exception ignored) { }
        return fallback;
    }

    /**
     * Asks the detector for the current frame and sends it back. When detection
     * is stopped the camera is released, so there is nothing to send.
     */
    private void sendPhoto(final CommandBus.Responder responder) {
        if (!PreferencesHelper.GetIsActive()) {
            reply(responder, "detection is stopped, camera is released");
            return;
        }

        final RawPicture[] holder = new RawPicture[1];
        IGetRawPictureCallback callback = new IGetRawPictureCallback() {
            @Override
            public void OnGetRawPicture() {
                RawPicture picture = holder[0];
                if (picture == null) return;
                byte[] jpg = picture.getJpg();
                if (jpg == null || jpg.length == 0) {
                    reply(responder, "no frame available");
                    return;
                }
                if (responder != null) responder.sendPhoto(jpg, "motion detector");
            }
        };
        holder[0] = new RawPicture(callback);
        MediatorMD.GetRawPciture(holder[0], false);
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
