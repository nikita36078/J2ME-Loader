/*
 * Copyright 2023 Yury Kharchenko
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

package ru.playsoftware.j2meloader.appsdb;

import static ru.playsoftware.j2meloader.util.Constants.PREF_APP_SORT;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import androidx.sqlite.db.SupportSQLiteProgram;
import androidx.sqlite.db.SupportSQLiteQuery;

import ru.playsoftware.j2meloader.EmulatorApplication;
import ru.playsoftware.j2meloader.R;

public class MutableSortSQLiteQuery implements SupportSQLiteQuery {
	private static final String SELECT = "SELECT * FROM apps ORDER BY ";
	/** favorites are always pinned first, ordered by the time they were favorited */
	private static final String FAVORITES_FIRST = "favorite DESC, favoritedAt DESC, ";
	/** default: recently played first (favorites are pinned on top of everything) */
	public static final int SORT_DEFAULT = 3 | 0x80000000;
	private final String[] orderTerms;
	private int sortVariant;

	MutableSortSQLiteQuery() {
		Context context = EmulatorApplication.getInstance();
		SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
		orderTerms = context.getResources().getStringArray(R.array.pref_app_sort_values);
		try {
			sortVariant = sanitize(preferences.getInt(PREF_APP_SORT, SORT_DEFAULT));
		} catch (Exception e) {
			sortVariant = preferences.getString(PREF_APP_SORT, "name").equals("name") ? 0 : 1;
			preferences.edit().putInt(PREF_APP_SORT, sortVariant).apply();
		}
	}

	/**
	 * Sort options were removed in newer versions; map stale stored variants
	 * onto the default so the ORDER BY template index stays in range.
	 */
	private int sanitize(int variant) {
		if ((variant & 0x7FFFFFFF) >= orderTerms.length) {
			variant = SORT_DEFAULT | (variant & 0x80000000);
		}
		return variant;
	}

	@NonNull
	@Override
	public String getSql() {
		int sortVariant = this.sortVariant;
		String order = sortVariant >= 0 ? " ASC" : " DESC";
		return SELECT + FAVORITES_FIRST + String.format(orderTerms[sortVariant & 0x7FFFFFFF], order);
	}

	@Override
	public void bindTo(@NonNull SupportSQLiteProgram statement) {
	}

	@Override
	public int getArgCount() {
		return 0;
	}

	boolean setSort(int variant) {
		variant = sanitize(variant);
		if (variant == sortVariant) {
			return false;
		}
		sortVariant = variant;
		return true;
	}
}
