package com.sarat.bookrequest.dto;

/** One day of the admin activity heatmap: pages delivered that day
 *  (sum of PAGES_UPDATED deltas), date as yyyy-MM-dd (America/Chicago). */
public record HeatmapDayResponse(String date, long pages) {
}
