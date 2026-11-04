package com.dozor.wmotiondetector.motiondetector.commands;

import android.content.Context;

import java.io.File;


import java.util.List;
import java.util.Locale;

import com.dozor.common.FileStructure;
import com.dozor.common.Helper;
import com.dozor.common.commands.CommandBus;
import com.dozor.wmotiondetector.R;
import com.dozor.wmotiondetector.Module;
import com.dozor.wmotiondetector.motiondetector.Common.RawPicture;
import com.dozor.wmotiondetector.motiondetector.Detector.CamearaProps;
import com.dozor.wmotiondetector.motiondetector.Detector.CameraPropHelper;
import com.dozor.wmotiondetector.motiondetector.Detector.Torch;
import com.dozor.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import com.dozor.wmotiondetector.motiondetector.Mediator.MediatorMD;
import com.dozor.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Remote commands for the detector.
 *
 * Command texts are the same ones the previous generation used, so a user who
 * knows "set delta 12" does not have to relearn anything:
 *
 *   help | start | stop | turn | info
 *   get delta | set delta <n>
 *   get camera | set camera <n>
 *   get size   | set size <n>
 *   get angle  | set angle <n>
 *   photo
 *
 * Commands are case-insensitive and tolerate a leading "/" and extra spaces.
 * "get size" and "get angle" list every available value together with the
 * current one, so the reply itself answers "what can I set here?".
 *
 * Detection on/off only flips IS_ACTIVE: the module and its settings stay
 * alive, exactly as the local settings screen does.
 */
public class DetectorCommands implements CommandBus.Handler {

    private static final String HELP = com.dozor.common.commands.CommandHelp.TEXT;

    private final Context context;

    public DetectorCommands(Context c) {
        context = c;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = normalize(raw);
        if (command.isEmpty()) return false;

        if ("help".equals(command) || "?".equals(command)) {
            reply(responder, HELP);
            return true;
        }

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

        if ("flash".equals(command)) command = "get flash";

        if ("get flash".equals(command)) {
            reply(responder, flashState());
            return true;
        }
        if ("flashon".equals(command) || "set flash on".equals(command)
                || "set flash true".equals(command) || "flash on".equals(command)) {
            return switchFlash(responder, true);
        }
        if ("flashoff".equals(command) || "set flash off".equals(command)
                || "set flash false".equals(command) || "flash off".equals(command)) {
            return switchFlash(responder, false);
        }

        // Short aliases: the bot command menu cannot contain spaces.
        if ("log".equals(command)) {
            sendLogs(responder);
            return true;
        }
        if ("delta".equals(command) || "threshold".equals(command)
                || "camera".equals(command) || "size".equals(command) || "angle".equals(command)) {
            command = "get " + command;
        }

        if ("get delta".equals(command) || "get threshold".equals(command)) {
            reply(responder, "delta = " + PreferencesHelper.getDelta()
                    + "\nuse: /set delta <0..100>");
            return true;
        }
        if (command.startsWith("set delta ") || command.startsWith("set threshold ")) {
            String valueText = command.startsWith("set delta ")
                    ? command.substring("set delta ".length())
                    : command.substring("set threshold ".length());
            Integer value = parseInt(valueText);
            if (value == null) return replyInvalid(responder, "/set delta <number>");
            PreferencesHelper.setDelta(value);
            reply(responder, "delta = " + PreferencesHelper.getDelta());
            return true;
        }

        if ("get camera".equals(command)) {
            reply(responder, cameraList());
            return true;
        }
        if (command.startsWith("set camera ")) {
            Integer value = parseInt(command.substring("set camera ".length()));
            if (value == null) return replyInvalid(responder, "/set camera <index>");
            PreferencesHelper.setCameraIdx(Math.max(0, value));
            MediatorMD.OnCommandExcecuted("set camera");
            reply(responder, cameraList());
            return true;
        }

        if ("get size".equals(command)) {
            reply(responder, sizeList());
            return true;
        }
        if (command.startsWith("set size ")) {
            Integer value = parseInt(command.substring("set size ".length()));
            if (value == null) return replyInvalid(responder, "/set size <index>");
            PreferencesHelper.setCameraSizeIdx(Math.max(0, value));
            // Keep the cached list in sync so the answer describes the choice,
            // not the size the camera last produced.
            CameraPropHelper.setCachedCurrent(value);
            MediatorMD.OnCommandExcecuted("set size");
            reply(responder, sizeList());
            return true;
        }

        if ("get angle".equals(command)) {
            reply(responder, angleList());
            return true;
        }
        if (command.startsWith("set angle ")) {
            Integer value = parseInt(command.substring("set angle ".length()));
            if (value == null) return replyInvalid(responder, "/set angle <0|1|2|3>");
            PreferencesHelper.setCameraAngleIdx(angleIndex(value));
            reply(responder, angleList());
            return true;
        }

        if ("get log".equals(command)) {
            sendLogs(responder);
            return true;
        }

        if ("photo".equals(command)) {
            sendPhoto(responder, false);
            return true;
        }
        if ("photoflash".equals(command) || "flashphoto".equals(command)) {
            sendPhoto(responder, true);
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

    /** Trims, drops the leading slash and lowercases: SToP, /stop and STOP all work. */
    private static String normalize(String raw) {
        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ");
        return command.toLowerCase(Locale.US);
    }

    /** "Фонарик включён" or an honest explanation why the light cannot be used. */
    private String flashState() {
        if (!Torch.isSupported(context)) {
            return "фонарик недоступен: у камеры нет вспышки";
        }
        return "фонарик " + (PreferencesHelper.getFlashOn() ? "включён" : "выключен")
                + "\nuse: /set flash on | off (aliases /flashon, /flashoff)";
    }

    private boolean switchFlash(CommandBus.Responder responder, boolean on) {
        if (!Torch.isSupported(context)) {
            reply(responder, "фонарик недоступен: у камеры нет вспышки");
            return true;
        }
        boolean ok = Torch.setEnabled(context, on);
        if (!ok) {
            reply(responder, "не удалось переключить фонарик: камера занята другой программой");
            return true;
        }
        reply(responder, on ? "фонарик включён" : "фонарик выключен");
        return true;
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
        sb.append("\nangle = ").append(angleValue());
        return sb.toString();
    }

    private String cameraList() {
        CamearaProps props = CameraPropHelper.getPropsCamera();
        int current = clamp(PreferencesHelper.getCameraIdx(), 0, Math.max(0, props.values.size() - 1));
        StringBuilder sb = new StringBuilder();
        sb.append("camera = ").append(current);
        if (current < props.values.size()) sb.append(" (").append(props.values.get(current)).append(")");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i));
        }
        sb.append("\nuse: set camera <index>");
        return sb.toString();
    }

    /** Live camera parameters when it is open, otherwise the last known list. */
    private CamearaProps sizeProps() {
        CamearaProps props = MediatorMD.GetCameraProps("size");
        if (props == null || props.values == null || props.values.isEmpty()) {
            props = CameraPropHelper.getCachedCameraSize();
        }
        if (props.values == null || props.values.isEmpty()) {
            // Nothing cached yet: read the parameters directly, they do not change
            // while the camera is released.
            props = CameraPropHelper.readSizesNow(PreferencesHelper.getCameraIdx());
        }
        return props;
    }

    private String sizeList() {
        CamearaProps props = sizeProps();
        int current = PreferencesHelper.getCameraSizeIdx();
        StringBuilder sb = new StringBuilder();
        sb.append("size = ").append(current);

        if (props == null || props.values == null || props.values.isEmpty()) {
            sb.append("\nthe camera has not been read yet, so the sizes are unknown.");
            sb.append("\nrun detection once (start), then the list stays available even when stopped");
            return sb.toString();
        }

        // The answer describes what was chosen; props.current is where the camera
        // happens to be right now and is stale while it is released.
        int idx = clamp(current, 0, props.values.size() - 1);
        sb.append(" (").append(props.values.get(idx)).append(")");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i));
        }
        sb.append("\nuse: set size <index>");
        return sb.toString();
    }

    private String angleList() {
        CamearaProps props = CameraPropHelper.getPropsCameraAngle();
        int current = clamp(PreferencesHelper.getCameraAngleIdx(), 0, Math.max(0, props.values.size() - 1));
        StringBuilder sb = new StringBuilder();
        sb.append("angle = ").append(current).append(" (").append(CameraPropHelper.getAngle(current)).append("°)");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i)).append("°");
        }
        sb.append("\nuse: set angle <index> (degrees are accepted too: 0, 90, 180, 270)");
        return sb.toString();
    }

    private String cameraValue() {
        CamearaProps props = CameraPropHelper.getPropsCamera();
        int current = clamp(PreferencesHelper.getCameraIdx(), 0, Math.max(0, props.values.size() - 1));
        return current < props.values.size()
                ? current + " (" + props.values.get(current) + ")"
                : String.valueOf(current);
    }

    private String sizeValue() {
        return describe(sizeProps(), String.valueOf(PreferencesHelper.getCameraSizeIdx()));
    }

    private String angleValue() {
        int idx = PreferencesHelper.getCameraAngleIdx();
        return idx + " (" + CameraPropHelper.getAngle(idx) + "°)";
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
     * Asks the detector for a frame. With detection off the camera is opened for
     * this one shot and released afterwards, so the command works either way.
     */
    /**
     * Takes one frame and sends it to the chat.
     *
     * With flash the torch is switched on for the shot and restored to the previous
     * state afterwards: if the user had the light on for detection it stays on, if
     * not it goes off again as soon as the frame is captured.
     */
    private void sendPhoto(final CommandBus.Responder responder, final boolean flash) {
        final boolean wasOn = PreferencesHelper.getFlashOn();
        final boolean restoreFlash = flash && !wasOn;

        if (flash) Torch.setEnabled(context, true);

        final RawPicture[] holder = new RawPicture[1];
        final java.util.concurrent.atomic.AtomicBoolean answered =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

        IGetRawPictureCallback callback = new IGetRawPictureCallback() {
            @Override
            public void OnGetRawPicture() {
                if (!answered.compareAndSet(false, true)) return;
                handler.removeCallbacksAndMessages(null);

                try {
                    RawPicture picture = holder[0];
                    byte[] jpg = picture == null ? null : picture.getJpg();
                    if (jpg == null || jpg.length == 0) {
                        reply(responder, "no frame available");
                        return;
                    }
                    if (responder != null) responder.sendPhoto(jpg, Helper.getNowDT());
                } finally {
                    if (restoreFlash) Torch.setEnabled(context, false);
                }
            }
        };

        holder[0] = new RawPicture(callback);

        // The lamp needs a moment to reach full brightness, otherwise the frame is
        // taken before the scene is lit.
        if (flash) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { MediatorMD.CaptureOnce(holder[0]); }
            }, 400L);
        } else {
            MediatorMD.CaptureOnce(holder[0]);
        }

        // The camera may be released or busy; do not leave the chat without an answer.
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (answered.compareAndSet(false, true)) {
                    if (restoreFlash) Torch.setEnabled(context, false);
                    reply(responder, "camera did not produce a frame");
                }
            }
        }, 8000);
    }
    /**
     * Sends the log files as attachments: a tail in the chat is hard to read,
     * while the whole file can be inspected on a computer.
     */
    private void sendLogs(CommandBus.Responder responder) {
        if (responder == null) return;

        String stamp = Helper.getNowDT();
        File motion = new File(FileStructure.getLogDir(), "motion.log");
        File logback = new File(FileStructure.getWorkFilesDir(context), "d2s.log.txt");

        if (motion.exists()) responder.sendFile(motion.getAbsolutePath(), "motion.log — " + stamp);
        if (logback.exists()) responder.sendFile(logback.getAbsolutePath(), "d2s.log.txt — " + stamp);

        if (!motion.exists() && !logback.exists()) responder.sendText("log files are empty");
    }
    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** Accepts an index 0..3 or an angle in degrees. */
    private static int angleIndex(int value) {
        if (value == 90) return 1;
        if (value == 180) return 2;
        if (value == 270) return 3;
        return clamp(value, 0, 3);
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
