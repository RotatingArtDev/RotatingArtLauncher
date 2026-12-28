package com.app.ralaunch.utils.launch;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IInstaller {
    int run(String assembly, in Bundle environment, in ParcelFileDescriptor output);
}
