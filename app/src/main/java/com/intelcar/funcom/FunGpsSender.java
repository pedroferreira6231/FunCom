package com.intelcar.funcom;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/** Entrega explícita da APP de comunicação à FunGPS. */
public final class FunGpsSender {
    public static final String FUNGPS_PACKAGE = "com.intelcar.app";
    public static final String FUNGPS_RECEIVER = "com.intelcar.app.WrittenRoomReceiver";
    public static final String ACTION = "com.intelcar.app.WRITTEN_ROOM_COMMAND";
    public static final String EXTRA_COMMAND = "command";

    private FunGpsSender() { }

    public static boolean send(Context context, String rawCommand) {
        String command = WrittenCommandParser.canonicalize(rawCommand);
        if (context == null || command == null) return false;
        Intent intent = new Intent(ACTION)
                .setComponent(new ComponentName(FUNGPS_PACKAGE, FUNGPS_RECEIVER))
                .putExtra(EXTRA_COMMAND, command);
        context.sendBroadcast(intent);
        return true;
    }
}
