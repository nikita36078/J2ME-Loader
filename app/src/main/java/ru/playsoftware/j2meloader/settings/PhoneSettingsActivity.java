package ru.playsoftware.j2meloader.settings;

import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.base.BaseActivity;
import ru.playsoftware.j2meloader.home.HomeKeypadView;
import ru.playsoftware.j2meloader.home.PhoneLayout;
import ru.playsoftware.j2meloader.home.ScreenHost;
import ru.playsoftware.j2meloader.home.ScreenMenuView;
import ru.playsoftware.j2meloader.home.SkinFrame;

/** Settings shown inside the phone screen and driven by the phone keypad. */
public class PhoneSettingsActivity extends BaseActivity implements ScreenHost {
	private ScreenMenuView menu;
	private PhoneLayout phoneLayout;

	private PhoneSettingsFragment fragment() {
		return (PhoneSettingsFragment) getSupportFragmentManager().findFragmentById(R.id.settings_fragment);
	}

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		ru.playsoftware.j2meloader.util.Immersive.apply(this);
		setContentView(R.layout.activity_phone_settings);
		ActionBar bar = getSupportActionBar();
		if (bar != null) bar.hide();
		((android.widget.ImageView) findViewById(R.id.ps_wallpaper))
				.setImageDrawable(ru.playsoftware.j2meloader.util.Wallpaper.resolve(this));
		ru.playsoftware.j2meloader.util.Fonts.reload(this);
		ru.playsoftware.j2meloader.util.Fonts.setViewScale(1f);
		ru.playsoftware.j2meloader.util.Fonts.setVirtual(0f);
		ru.playsoftware.j2meloader.util.ScreenBounds.set(findViewById(R.id.ps_screen));
		menu = findViewById(R.id.ps_menu);
		menu.setDrawBar(false);
		menu.setOnHide(this::updateSoft);
		LinearLayout body = findViewById(R.id.home_body);
		SkinFrame skin = findViewById(R.id.home_skin);
		boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
		skin.setSkin(true, land);
		final HomeKeypadView.Listener l = new HomeKeypadView.Listener() {
			@Override
			public void onMove(int dRow, int dCol) {
				PhoneSettingsFragment f = fragment();
				if (f == null) return;
				if (dRow != 0) f.move(dRow);
				else if (dCol != 0) f.moveSide(dCol);
			}

			@Override
			public void onOk() {
				PhoneSettingsFragment f = fragment();
				if (f != null) f.activate();
			}

			@Override
			public void onNumber(int number) {
			}

			@Override
			public void onSoftLeft() {
				onOk();
			}

			@Override
			public void onSoftRight() {
				doBack();
			}

			@Override
			public void onEnd() {
				doBack();
			}
		};
		final ru.playsoftware.j2meloader.home.PhoneKeypadView.KeyListener keys = HomeKeypadView.wrap(l);
		phoneLayout = new PhoneLayout(this, body, skin, (key, action) -> {
			if (menu.handleKey(key, action)) {
				updateSoft();
				return;
			}
			keys.onKey(key, action);
		}, true);
		phoneLayout.apply(land);
		findViewById(R.id.home_root).setBackgroundColor(phoneLayout.panelColor());
		skin.setBrand("ArigatoMe", phoneLayout.panelColor());
		try {
			ru.playsoftware.j2meloader.config.ProfileModel pm0 = ru.playsoftware.j2meloader.config.PhoneProfiles
					.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(this));
			ru.playsoftware.j2meloader.home.Brand.setCurrent(pm0.phoneBrand, "light".equals(pm0.uiTheme));
			findViewById(R.id.soft_bar).setBackgroundColor(0xFF000000 | ru.playsoftware.j2meloader.home.Brand.cur().title);
			for (int id : new int[]{R.id.ps_left, R.id.ps_center, R.id.ps_right}) {
				((android.widget.TextView) findViewById(id)).setTextColor(ru.playsoftware.j2meloader.home.Brand.titleFg());
			}
		} catch (Throwable ignored) {
		}
		ru.playsoftware.j2meloader.util.Fonts.apply((android.widget.TextView) findViewById(R.id.ps_left), 1f);
		ru.playsoftware.j2meloader.util.Fonts.apply((android.widget.TextView) findViewById(R.id.ps_center), 1f);
		ru.playsoftware.j2meloader.util.Fonts.apply((android.widget.TextView) findViewById(R.id.ps_right), 1f);
		findViewById(R.id.ps_left).setOnClickListener(v -> l.onOk());
		findViewById(R.id.ps_right).setOnClickListener(v -> doBack());
		getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				doBack();
			}
		});
		updateSoft();
	}

	@Override
	public boolean toast(CharSequence text) {
		ru.playsoftware.j2meloader.util.ScreenToast.showIn((android.view.ViewGroup) findViewById(R.id.ps_screen), text);
		return true;
	}

	private void doBack() {
		if (menu.isShowing()) {
			menu.hide();
		} else {
			finish();
		}
	}

	private void updateSoft() {
		TextView l = findViewById(R.id.ps_left);
		TextView r = findViewById(R.id.ps_right);
		if (menu.isShowing()) {
			l.setText(menu.getLeftLabel());
			r.setText(menu.getRightLabel());
		} else {
			l.setText(R.string.soft_select);
			r.setText(R.string.soft_back);
		}
	}

	@Override
	public void screenMenu(String title, String[] items, int selected, java.util.function.IntConsumer onPick) {
		menu.showList(title, items, selected, onPick);
		updateSoft();
	}

	@Override
	public void screenConfirm(String title, String message, Runnable onYes) {
		menu.showConfirm(title, message, onYes);
		updateSoft();
	}

	@Override
	public void screenMessage(String title, String message) {
		menu.showMessage(title, message);
		updateSoft();
	}
}
