package com.maks3592.sprint;

import android.content.*;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public final class UpdateStatus extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "Установка обновления прервана", Toast.LENGTH_LONG).show();
        }
    }
}
