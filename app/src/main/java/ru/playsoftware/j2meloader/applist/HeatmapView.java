/*
 * Copyright 2026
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

package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.StatsDaily;

/**
 * GitHub-style activity heatmap: one column per week, one cell per day,
 * darker cell = more play time that day. Shows the last {@link #WEEKS}
 * weeks ending with the current week.
 */
public class HeatmapView extends View {
	private static final int WEEKS = 26;
	private static final int LEVELS = 5; // L0 (empty) .. L4 (busiest)
	private static final long DAY_MS = 24L * 3600 * 1000;

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final int[] levelColors = new int[LEVELS];
	private final Map<Long, Long> msByDay = new HashMap<>();
	private long maxMs = 0;

	private float cellSize;
	private float gap;

	public HeatmapView(Context context, @Nullable AttributeSet attrs) {
		super(context, attrs);
		paint.setStyle(Paint.Style.FILL);
		gap = dp(2);
	}

	/** feed per-day totals; the view re-measures and redraws */
	public void setData(Iterable<StatsDaily> rows) {
		msByDay.clear();
		maxMs = 0;
		if (rows != null) {
			for (StatsDaily row : rows) {
				if (row.getMs() > 0) {
					msByDay.put(row.getDay(), row.getMs());
					maxMs = Math.max(maxMs, row.getMs());
				}
			}
		}
		requestLayout();
		invalidate();
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		int width = MeasureSpec.getSize(widthMeasureSpec);
		// fit WEEKS columns into the available width
		cellSize = (width - gap * (WEEKS - 1)) / (float) WEEKS;
		if (cellSize < dp(6)) {
			cellSize = dp(6);
		}
		float height = 7 * cellSize + 6 * gap + dp(2);
		setMeasuredDimension(width, Math.round(height));
	}

	@Override
	protected void onDraw(Canvas canvas) {
		Context context = getContext();
		levelColors[0] = ContextCompat.getColor(context, R.color.heatmap_l0);
		levelColors[1] = ContextCompat.getColor(context, R.color.heatmap_l1);
		levelColors[2] = ContextCompat.getColor(context, R.color.heatmap_l2);
		levelColors[3] = ContextCompat.getColor(context, R.color.heatmap_l3);
		levelColors[4] = ContextCompat.getColor(context, R.color.heatmap_l4);

		// Monday of the week containing (today - WEEKS*7 + 1 days)
		Calendar cal = Calendar.getInstance();
		long today = StatsDaily.epochDay(System.currentTimeMillis());
		long start = today - (long) WEEKS * 7;
		cal.setTimeInMillis(start * DAY_MS);
		shiftToMonday(cal);

		float radius = cellSize / 4;
		for (int week = 0; week < WEEKS; week++) {
			for (int dow = 0; dow < 7; dow++) {
				long day = StatsDaily.epochDay(cal.getTimeInMillis());
				cal.add(Calendar.DAY_OF_YEAR, 1);
				if (day > today) {
					// future days inside the current week: leave blank
					continue;
				}
				Long ms = msByDay.get(day);
				paint.setColor(levelColors[level(ms == null ? 0 : ms)]);
				float left = week * (cellSize + gap);
				float top = dow * (cellSize + gap);
				canvas.drawRoundRect(left, top, left + cellSize, top + cellSize,
						radius, radius, paint);
			}
		}
	}

	/** map a day's play time to a color level, scaled to the busiest day */
	private int level(long ms) {
		if (ms <= 0 || maxMs <= 0) {
			return 0;
		}
		// 1..4, proportional to maxMs (a day at max always hits L4)
		return (int) Math.max(1, Math.min(4, Math.round(ms * 4.0 / maxMs)));
	}

	private static void shiftToMonday(Calendar cal) {
		// Calendar.SUNDAY=1 .. SATURDAY=7; Monday should start the column
		int dow = cal.get(Calendar.DAY_OF_WEEK);
		int back = dow == Calendar.SUNDAY ? 6 : dow - Calendar.MONDAY;
		cal.add(Calendar.DAY_OF_YEAR, -back);
	}

	private float dp(float value) {
		return value * getResources().getDisplayMetrics().density;
	}
}
