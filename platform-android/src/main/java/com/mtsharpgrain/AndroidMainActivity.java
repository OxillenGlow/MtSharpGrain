package com.mtsharpgrain;

import android.os.Bundle;
import androidx.fragment.app.FragmentActivity;

public class AndroidMainActivity extends FragmentActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(android.R.id.content, new AndroidGameFragment())
                    .commit();
        }
    }
}
