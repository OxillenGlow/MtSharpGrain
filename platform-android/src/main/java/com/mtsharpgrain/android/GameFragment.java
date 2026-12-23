package com.mtsharpgrain.android;

import com.jme3.app.AndroidHarnessFragment;
import com.mtsharpgrain.Main;

public class GameFragment extends AndroidHarnessFragment {
    public GameFragment() {
        appClass = Main.class.getName();
        exitOnEsc = true;
    }
}
