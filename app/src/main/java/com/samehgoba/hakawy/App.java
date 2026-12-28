package com.samehgoba.hakawy;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.samehgoba.hakawy.data.Db;
import com.samehgoba.hakawy.util.Prefs;

public class App extends Application {

    private static App instance;
    private Db db;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Prefs.init(this);
        // The app speaks Egyptian Arabic and lays out right to left, whatever the phone language is.
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar-EG"));
        AppCompatDelegate.setDefaultNightMode(Prefs.nightMode());
        db = new Db(this);
    }

    public static App get() {
        return instance;
    }

    public Db db() {
        return db;
    }
}
