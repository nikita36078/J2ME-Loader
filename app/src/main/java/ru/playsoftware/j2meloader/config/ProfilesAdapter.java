/*
 * Copyright 2018 Nikita Shakarun
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.config;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;

import ru.playsoftware.j2meloader.R;

public class ProfilesAdapter extends BaseAdapter {
	private ArrayList<Profile> list;
	private final LayoutInflater layoutInflater;
	private Profile def;

	ProfilesAdapter(LayoutInflater layoutInflater, ArrayList<Profile> list) {
		if (list != null) {
			this.list = list;
			Collections.sort(list);
		}
		this.layoutInflater = layoutInflater;
	}

	@Override
	public int getCount() {
		return list.size();
	}

	@Override
	public Profile getItem(int position) {
		return list.get(position);
	}

	@Override
	public long getItemId(int position) {
		return position;
	}

	@Override
	public View getView(int position, View view, ViewGroup viewGroup) {
		ViewHolder holder;
		if (view == null) {
			view = layoutInflater.inflate(R.layout.list_row_profile, viewGroup, false);
			holder = new ViewHolder();
			holder.name = view.findViewById(R.id.profile_name);
			holder.setDefault = view.findViewById(R.id.profile_switch);
			view.setTag(holder);
		} else {
			holder = (ViewHolder) view.getTag();
		}

		Profile profile = list.get(position);
		holder.name.setText(profile.getName());

		// clear the listener before setting checked state, otherwise recycled
		// rows would fire the previous row's toggle callback
		holder.setDefault.setOnCheckedChangeListener(null);
		holder.setDefault.setChecked(profile == def);
		holder.setDefault.setOnCheckedChangeListener((button, isChecked) -> {
			if (listener != null) {
				listener.onDefaultToggled(profile, isChecked);
			}
		});
		// the switch is focusable and clickable, which steals touches from the
		// row: keep the long-press context menu working over the whole row
		holder.setDefault.setLongClickable(false);

		return view;
	}

	void removeItem(int position) {
		list.remove(position);
		notifyDataSetChanged();
	}

	public void setDefault(Profile profile) {
		def = profile;
		notifyDataSetChanged();
	}

	void addItem(Profile profile) {
		if (!list.contains(profile)) {
			list.add(profile);
			Collections.sort(list);
			notifyDataSetChanged();
		}
	}

	public Profile getDefault() {
		return def;
	}

	interface OnDefaultToggledListener {
		void onDefaultToggled(Profile profile, boolean isChecked);
	}

	private OnDefaultToggledListener listener;

	void setOnDefaultToggledListener(OnDefaultToggledListener listener) {
		this.listener = listener;
	}

	private static class ViewHolder {
		TextView name;
		Switch setDefault;
	}
}
