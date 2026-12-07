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
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.StatsDaily;

/**
 * GitHub-style activity heatmap: one column per week (Monday first), one
 * cell per day, darker cell = more play time that day. Shows the last
 * {@link #WEEKS} weeks ending with the current week, with GitHub-like axis
 * labels: short weekday names on the left (Mon/Wed/Fri rows) and month
 * names along the top.
 */
public class HeatmapView extends View {
	static final int WEEKS = 52;
	private static final int LEVELS = 5; // L0 (empty) .. L4 (busiest)
	private static final long DAY_MS = 24L * 3600 * 1000;
	// rows (0=Monday .. 6=Sunday) that get a weekday label, like GitHub
	private static final int[] LABEL_ROWS = {0, 2, 4};

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final int[] levelColors = new int[LEVELS];
	private final Map<Long, Long> msByDay = new HashMap<>();
	private long maxMs = 0;

	private float cellSize;
	private float gap;
	private float leftPad;
	private float topPad;
	private int labelColor;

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
		labelPaint.setTextSize(dp(9));
		// reserve gutters for the axis labels
		leftPad = dp(4);
		for (int row : LABEL_ROWS) {
			leftPad = Math.max(leftPad,
					labelPaint.measureText(weekdayName(row)) + dp(6));
		}
		topPad = dp(13);
		// stretch the WEEKS columns across the full available width so the
		// side gaps stay minimal on every screen shape; with 52 columns on
		// a narrow phone the cell pitch shrinks, so tighten the gap too
		gap = dp(2);
		cellSize = (width - leftPad - gap * (WEEKS - 1)) / (float) WEEKS;
		if (cellSize < dp(6)) {
			gap = dp(1);
			cellSize = (width - leftPad - gap * (WEEKS - 1)) / (float) WEEKS;
		}
		float legendRow = Math.max(cellSize, dp(11)) + dp(4);
		float height = topPad + 7 * cellSize + 6 * gap + legendRow + dp(2);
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
		if (labelColor == 0) {
			int[] attrs = {android.R.attr.textColorSecondary};
			TypedArray ta = context.getTheme().obtainStyledAttributes(attrs);
			labelColor = ta.getColor(0, 0xFF808080);
			ta.recycle();
		}

		long today = StatsDaily.epochDay(System.currentTimeMillis());
		// anchor at local noon of today (avoids timezone edge cases), then
		// step back to the Monday of the oldest shown week. Anchoring on the
		// current week guarantees that today's cell is inside the grid.
		Calendar cal = Calendar.getInstance();
		cal.setTimeInMillis(today * DAY_MS + DAY_MS / 2);
		shiftToMonday(cal);
		long mondayThisWeek = StatsDaily.epochDay(cal.getTimeInMillis());
		cal.setTimeInMillis((mondayThisWeek - (long) (WEEKS - 1) * 7) * DAY_MS + DAY_MS / 2);

		float radius = cellSize / 4;
		Paint.FontMetrics fm = labelPaint.getFontMetrics();
		labelPaint.setTextAlign(Paint.Align.LEFT);

		int prevMonth = -1;
		int lastLabelWeek = -10;
		for (int week = 0; week < WEEKS; week++) {
			float left = leftPad + week * (cellSize + gap);
			// month of the column's Thursday decides its label, like GitHub:
			// a month starting mid-week (e.g. on a Tuesday) still labels this
			// column instead of leaking into the next one
			int month = monthOfThursday(cal);
			// label a column when the month changes, keeping at least 3
			// columns between labels so they never overlap
			if (month != prevMonth && week - lastLabelWeek >= 3) {
				labelPaint.setColor(labelColor);
				String monthName = monthName(month);
				// clamp so the label never runs off the right edge
				float x = Math.min(left, getWidth() - labelPaint.measureText(monthName));
				canvas.drawText(monthName, x, topPad - dp(3), labelPaint);
				lastLabelWeek = week;
			}
			prevMonth = month;

			for (int dow = 0; dow < 7; dow++) {
				long day = StatsDaily.epochDay(cal.getTimeInMillis());
				cal.add(Calendar.DAY_OF_YEAR, 1);
				float top = topPad + dow * (cellSize + gap);
				if (day > today) {
					// future days inside the current week: leave blank
					continue;
				}
				Long ms = msByDay.get(day);
				paint.setColor(levelColors[level(ms == null ? 0 : ms)]);
				canvas.drawRoundRect(left, top, left + cellSize, top + cellSize,
						radius, radius, paint);
			}
		}

		// weekday labels, right-aligned in the left gutter
		labelPaint.setTextAlign(Paint.Align.RIGHT);
		labelPaint.setColor(labelColor);
		for (int row : LABEL_ROWS) {
			float top = topPad + row * (cellSize + gap);
			float baseline = top + cellSize / 2 - (fm.ascent + fm.descent) / 2;
			canvas.drawText(weekdayName(row), leftPad - dp(4), baseline, labelPaint);
		}

		drawLegend(canvas, context, fm);
	}

	/** "Less [L0][L1][L2][L3][L4] More", right-aligned below the grid */
	private void drawLegend(Canvas canvas, Context context, Paint.FontMetrics fm) {
		float legendCell = Math.max(cellSize, dp(11));
		float legendGap = dp(3);
		float legendTop = topPad + 7 * cellSize + 6 * gap + dp(4);
		float baseline = legendTop + legendCell / 2 - (fm.ascent + fm.descent) / 2;
		String less = context.getString(R.string.dash_heatmap_less);
		String more = context.getString(R.string.dash_heatmap_more);
		float squaresW = LEVELS * legendCell + (LEVELS - 1) * legendGap;
		float textGap = dp(4);
		float totalW = labelPaint.measureText(less) + textGap + squaresW + textGap
				+ labelPaint.measureText(more);
		float x = getWidth() - totalW;

		labelPaint.setTextAlign(Paint.Align.LEFT);
		labelPaint.setColor(labelColor);
		canvas.drawText(less, x, baseline, labelPaint);
		x += labelPaint.measureText(less) + textGap;
		float radius = legendCell / 4;
		for (int lvl = 0; lvl < LEVELS; lvl++) {
			paint.setColor(levelColors[lvl]);
			canvas.drawRoundRect(x, legendTop, x + legendCell, legendTop + legendCell,
					radius, radius, paint);
			x += legendCell + legendGap;
		}
		x -= legendGap;
		canvas.drawText(more, x + textGap, baseline, labelPaint);
	}

	/** map a day's play time to a color level, scaled to the busiest day */
	private int level(long ms) {
		if (ms <= 0 || maxMs <= 0) {
			return 0;
		}
		// 1..4, proportional to maxMs (a day at max always hits L4)
		return (int) Math.max(1, Math.min(4, Math.round(ms * 4.0 / maxMs)));
	}

	/** localized short weekday name for a row index (0=Monday .. 6=Sunday) */
	private static String weekdayName(int row) {
		// Calendar.SUNDAY=1 .. SATURDAY=7; row 0 is Monday (=2)
		int calendarDow = row + 2;
		if (calendarDow > Calendar.SATURDAY) {
			calendarDow = Calendar.SUNDAY;
		}
		String name = DateFormatSymbols.getInstance(Locale.getDefault())
				.getShortWeekdays()[calendarDow];
		return name == null ? "" : name;
	}

	/** localized short month name for a Calendar.MONTH index */
	private static String monthName(int month) {
		String name = DateFormatSymbols.getInstance(Locale.getDefault())
				.getShortMonths()[month];
		return name == null ? "" : name;
	}

	/** month the week belongs to, judged by its Thursday (GitHub-style) */
	private static int monthOfThursday(Calendar monday) {
		Calendar c = (Calendar) monday.clone();
		c.add(Calendar.DAY_OF_YEAR, 3);
		return c.get(Calendar.MONTH);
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
