package com.silverwolf.glove;

import android.content.Context;
import android.content.SharedPreferences;

final class ModuleSettings {
    static final String PACKAGE_NAME = "com.silverwolf.glove";
    static final String FILE_NAME = "module_settings";
    static final String ENABLED = "enabled";
    static final boolean DEFAULT_ENABLED = true;

    private ModuleSettings() {}

    @SuppressWarnings("deprecation")
    static SharedPreferences open(Context context) {
        return context.getSharedPreferences(FILE_NAME, Context.MODE_WORLD_READABLE);
    }
}
