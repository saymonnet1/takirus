package delta2.system.common.messages;

import java.util.concurrent.CopyOnWriteArrayList;

import delta2.system.framework.interfaces.IMessageSend;

/**
 * Outgoing message bus: worker modules publish messages (hardware alarms,
 * photos, status texts) and every registered transport sends them.
 *
 * The previous generation routed everything through IBus with per-module
 * recipients; for notifications we only need "whoever can deliver, deliver".
 */
public final class MessageBus {

    /** A transport able to deliver a message. */
    public interface Sender {
        void send(IMessageSend msg);
    }

    private static final CopyOnWriteArrayList<Sender> SENDERS = new CopyOnWriteArrayList<>();

    private MessageBus() { }

    public static void registerSender(Sender sender) {
        if (sender != null && !SENDERS.contains(sender)) SENDERS.add(sender);
    }

    public static void unregisterSender(Sender sender) {
        if (sender != null) SENDERS.remove(sender);
    }

    /** Number of transports able to deliver right now; used by diagnostics. */
    public static int senderCount() {
        return SENDERS.size();
    }

    public static void publish(IMessageSend msg) {
        if (msg == null) return;
        for (Sender sender : SENDERS) {
            try {
                sender.send(msg);
            } catch (Exception ignored) {
                // One broken transport must not stop the others.
            }
        }
    }
}
