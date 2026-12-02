package ru.playsoftware.j2meloader.settings;

import android.os.Bundle;

import androidx.annotation.Nullable;

import ru.playsoftware.j2meloader.base.BaseActivity;

/** Android's "app preferences" entry: there is one settings screen only, the phone settings inside the phone. */
public class SettingsActivity extends BaseActivity {

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		startActivity(new android.content.Intent(this, PhoneSettingsActivity.class));
		finish();
	}
}
