package com.example.sptt;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PassengerDashboardActivity extends FragmentActivity implements OnMapReadyCallback {

    private static final String TAG = "PassengerDashboard";
    private static final int POLL_INTERVAL = 5000;

    private String passengerName;

    private GoogleMap mMap;
    private boolean mapReady = false;
    private Marker busMarker;
    private Marker nearestStopMarker;
    private Polyline routePolyline;
    private List<Marker> stopMarkers = new ArrayList<>();

    // Sorted master lists
    private List<String> allRouteNames = new ArrayList<>();
    private List<Integer> allRouteIds = new ArrayList<>();

    private String selectedRouteName = null;
    private Integer selectedRouteId = null;

    private List<LatLng> routePoints = new ArrayList<>();
    private List<LatLng> busStopPoints = new ArrayList<>();
    private List<String> busStopNames = new ArrayList<>();

    private RouteTrie routeTrie;

    private Handler pollHandler = new Handler();
    private Runnable pollRunnable;
    private boolean isTracking = false;

    private int currentNearestStopIndex = -1;
    private String currentNearestStopName = "";

    private TextView tvPassengerName, tvRouteSelector, tvBusStatus, tvNextStop, tvNoBus;
    private LinearLayout layoutBusInfo, llStopChips;
    private Button btnRefresh, btnFitRoute, btnTrackBus, btnLogout;

    private RequestQueue requestQueue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_passenger_dashboard);

        passengerName = getIntent().getStringExtra("passenger_name");
        requestQueue = Volley.newRequestQueue(this);

        bindViews();
        setupButtons();

        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.passengerMapFragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        loadAllRoutes();
    }

    private void bindViews() {
        tvPassengerName = findViewById(R.id.tvPassengerName);
        tvRouteSelector = findViewById(R.id.tvRouteSelector);
        tvBusStatus = findViewById(R.id.tvBusStatus);
        tvNextStop = findViewById(R.id.tvNextStop);
        tvNoBus = findViewById(R.id.tvNoBus);
        layoutBusInfo = findViewById(R.id.layoutBusInfo);
        llStopChips = findViewById(R.id.llStopChips);
        btnRefresh = findViewById(R.id.btnRefresh);
        btnFitRoute = findViewById(R.id.btnFitRoute);
        btnTrackBus = findViewById(R.id.btnTrackBus);
        btnLogout = findViewById(R.id.btnLogout);
        tvPassengerName.setText("Welcome, " + (passengerName != null ? passengerName : "Passenger"));
    }

    private void setupButtons() {
        tvRouteSelector.setOnClickListener(v -> showRouteSearchDialog());

        btnRefresh.setOnClickListener(v -> {
            if (selectedRouteName != null) {
                pollBusLocation();
                Toast.makeText(this, "Refreshing...", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Select a route first", Toast.LENGTH_SHORT).show();
            }
        });

        btnFitRoute.setOnClickListener(v -> fitMapToRoute());

        btnTrackBus.setOnClickListener(v -> {
            isTracking = !isTracking;
            btnTrackBus.setText(isTracking ? "🔴 Stop Tracking" : "📍 Track Bus");
            btnTrackBus.setBackgroundResource(isTracking
                    ? R.drawable.btn_outline_red : R.drawable.btn_rounded_blue);
            if (isTracking) Toast.makeText(this, "Tracking bus...", Toast.LENGTH_SHORT).show();
        });

        btnLogout.setOnClickListener(v -> confirmLogout());
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;
        mapReady = true;
        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.getUiSettings().setCompassEnabled(true);
        mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(27.7172, 85.3240), 13));
    }

    private void loadAllRoutes() {
        String url = Config.BASE_URL + "passenger_api.php?action=get_routes";
        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONArray arr = new JSONArray(response);

                        List<String> tempNames = new ArrayList<>();
                        List<Integer> tempIds = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject obj = arr.getJSONObject(i);
                            tempNames.add(obj.optString("route_name"));
                            tempIds.add(obj.optInt("id"));
                        }

                        List<Integer> order = new ArrayList<>();
                        for (int i = 0; i < tempNames.size(); i++) order.add(i);
                        Collections.sort(order,
                                (a, b) -> tempNames.get(a).compareToIgnoreCase(tempNames.get(b)));

                        allRouteNames.clear();
                        allRouteIds.clear();
                        for (int idx : order) {
                            allRouteNames.add(tempNames.get(idx));
                            allRouteIds.add(tempIds.get(idx));
                        }

                        routeTrie = new RouteTrie();
                        for (int i = 0; i < allRouteNames.size(); i++) {
                            routeTrie.insert(allRouteNames.get(i), i);
                        }

                    } catch (JSONException e) {
                        Toast.makeText(this, "Error loading routes", Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Network error loading routes", Toast.LENGTH_SHORT).show()
        );
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private void showRouteSearchDialog() {
        if (allRouteNames.isEmpty()) {
            Toast.makeText(this, "Routes not loaded yet, please wait...", Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_route_search, null);
        EditText etSearch = dialogView.findViewById(R.id.etRouteSearch);
        TextView tvClear = dialogView.findViewById(R.id.tvClearSearch);
        TextView tvResultCount = dialogView.findViewById(R.id.tvResultCount);
        ListView listView = dialogView.findViewById(R.id.listViewRoutes);

        final List<String> displayNames = new ArrayList<>(allRouteNames);
        final List<Integer> displayIds = new ArrayList<>(allRouteIds);

        ArrayAdapter<String> listAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, displayNames);
        listView.setAdapter(listAdapter);
        tvResultCount.setText(displayNames.size() + " routes");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Select Route")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .create();

        etSearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}

            public void afterTextChanged(Editable s) {}

            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim();
                tvClear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);

                displayNames.clear();
                displayIds.clear();

                if (query.isEmpty()) {
                    displayNames.addAll(allRouteNames);
                    displayIds.addAll(allRouteIds);
                    tvResultCount.setText(displayNames.size() + " routes");
                } else {
                    List<Integer> matches = routeTrie.search(query);

                    if (matches != null && !matches.isEmpty()) {
                        for (int idx : matches) {
                            displayNames.add(allRouteNames.get(idx));
                            displayIds.add(allRouteIds.get(idx));
                        }
                    }

                    if (displayNames.isEmpty()) {
                        String lq = query.toLowerCase();
                        for (int i = 0; i < allRouteNames.size(); i++) {
                            if (allRouteNames.get(i).toLowerCase().contains(lq)) {
                                displayNames.add(allRouteNames.get(i));
                                displayIds.add(allRouteIds.get(i));
                            }
                        }
                    }

                    tvResultCount.setText(displayNames.isEmpty()
                            ? "No routes found"
                            : displayNames.size() + " route(s) found");
                }

                listAdapter.notifyDataSetChanged();
            }
        });

        tvClear.setOnClickListener(v -> etSearch.setText(""));

        listView.setOnItemClickListener((parent, view, position, id) -> {
            selectedRouteName = displayNames.get(position);
            selectedRouteId = displayIds.get(position);
            tvRouteSelector.setText("🗺️  " + selectedRouteName);
            tvRouteSelector.setTextColor(Color.parseColor("#1565C0"));
            dialog.dismiss();
            onRouteSelected(selectedRouteId, selectedRouteName);
        });

        dialog.show();
        etSearch.requestFocus();
    }

    private void onRouteSelected(int routeId, String routeName) {
        stopPolling();
        clearMap();
        fetchRouteDetails(routeId);
        startPolling(routeName);
    }

    private void fetchRouteDetails(int routeId) {
        String url = Config.BASE_URL + "passenger_api.php?action=get_route_detail&id=" + routeId;
        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.optBoolean("success", false)) {
                            String stopsJson = json.getJSONObject("data").optString("stops", "[]");
                            loadRouteOnMap(stopsJson);
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Route detail error: " + e.getMessage());
                    }
                },
                error -> Log.e(TAG, "Route fetch error")
        );
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private void loadRouteOnMap(String stopsJson) {
        try {
            JSONArray arr = new JSONArray(stopsJson);
            routePoints.clear();
            busStopPoints.clear();
            busStopNames.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject pt = arr.getJSONObject(i);
                LatLng latLng = new LatLng(pt.getDouble("lat"), pt.getDouble("lng"));
                boolean isStop = pt.optBoolean("is_stop", false);
                String name = pt.optString("name", "Stop " + (i + 1));
                routePoints.add(latLng);
                if (isStop) {
                    busStopPoints.add(latLng);
                    busStopNames.add(name);
                }
            }
            if (mapReady) drawOnMap();
        } catch (JSONException e) {
            Log.e(TAG, "JSON error: " + e.getMessage());
        }
    }

    private void drawOnMap() {
        if (mMap == null || routePoints.isEmpty()) return;
        if (routePolyline != null) routePolyline.remove();
        routePolyline = mMap.addPolyline(new PolylineOptions()
                .addAll(routePoints).color(Color.parseColor("#1565C0")).width(7f).geodesic(true));
        for (Marker m : stopMarkers) m.remove();
        stopMarkers.clear();
        for (int i = 0; i < busStopPoints.size(); i++) {
            float color = (i == 0) ? BitmapDescriptorFactory.HUE_GREEN
                    : (i == busStopPoints.size() - 1) ? BitmapDescriptorFactory.HUE_RED
                    : BitmapDescriptorFactory.HUE_AZURE;
            String title = (i == 0) ? "🟢 START: " + busStopNames.get(i)
                    : (i == busStopPoints.size() - 1) ? "🔴 END: " + busStopNames.get(i)
                    : "🚏 " + busStopNames.get(i);
            stopMarkers.add(mMap.addMarker(new MarkerOptions()
                    .position(busStopPoints.get(i)).title(title)
                    .icon(BitmapDescriptorFactory.defaultMarker(color))));
        }
        updateStopChips();
        fitMapToRoute();
    }

    private void updateStopChips() {
        llStopChips.removeAllViews();
        for (int i = 0; i < busStopNames.size(); i++) {
            View chip = LayoutInflater.from(this).inflate(R.layout.item_stop_chip, llStopChips, false);
            TextView tv = chip.findViewById(R.id.tvStopLabel);
            int bgColor;
            String label;
            if (i == 0) {
                bgColor = Color.parseColor("#2E7D32");
                label = "🟢 " + busStopNames.get(i);
            } else if (i == busStopNames.size() - 1) {
                bgColor = Color.parseColor("#C62828");
                label = "🔴 " + busStopNames.get(i);
            } else {
                bgColor = Color.parseColor("#1565C0");
                label = "🚏 " + busStopNames.get(i);
            }
            tv.setText(label);
            chip.setBackground(makeChipBg(bgColor));
            final int idx = i;
            chip.setOnClickListener(v -> mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(busStopPoints.get(idx), 16)));
            llStopChips.addView(chip);
        }
    }

    private android.graphics.drawable.GradientDrawable makeChipBg(int color) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        d.setCornerRadius(40f);
        d.setColor(color);
        return d;
    }

    private void startPolling(String routeName) {
        stopPolling();
        pollRunnable = new Runnable() {
            @Override
            public void run() {
                pollBusLocation();
                pollHandler.postDelayed(this, POLL_INTERVAL);
            }
        };
        pollHandler.post(pollRunnable);
    }

    private void stopPolling() {
        if (pollRunnable != null) {
            pollHandler.removeCallbacks(pollRunnable);
            pollRunnable = null;
        }
    }

    private void pollBusLocation() {
        if (selectedRouteName == null) return;
        String url = Config.BASE_URL + "passenger_api.php?action=get_bus_location&route="
                + selectedRouteName.replace(" ", "%20");

        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.optBoolean("online", false)) {
                            LatLng latLng = new LatLng(json.getDouble("lat"), json.getDouble("lng"));
                            String name = json.optString("driver_name", "Bus");
                            String nextStop = json.optString("next_stop", "—");
                            JSONArray etaArr = json.optJSONArray("stops_eta");

                            updateBusOnMap(latLng, name);

                            // highlight nearest stop
                            highlightNearestStop(latLng);

                            // Update next stop display with name
                            if (nextStop != null && !nextStop.equals("—")) {
                                tvNextStop.setText("Next: " + nextStop);
                            } else {
                                tvNextStop.setText("Next: —");
                            }

                            showBusOnline(name, nextStop);

                            if (etaArr != null) updateStopChipsWithEta(etaArr);

                        } else {
                            showBusOffline();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Poll error: " + e.getMessage());
                    }
                },
                error -> Log.e(TAG, "Poll network error")
        );
        req.setRetryPolicy(new DefaultRetryPolicy(5000, 0, 1f));
        requestQueue.add(req);
    }

    private void highlightNearestStop(LatLng busLocation) {
        if (busStopPoints.isEmpty()) return;

        // Find the nearest stop to the bus
        int nearestIndex = 0;
        double minDistance = Double.MAX_VALUE;

        for (int i = 0; i < busStopPoints.size(); i++) {
            float[] results = new float[1];
            Location.distanceBetween(
                    busLocation.latitude, busLocation.longitude,
                    busStopPoints.get(i).latitude, busStopPoints.get(i).longitude,
                    results
            );
            double distance = results[0];

            if (distance < minDistance) {
                minDistance = distance;
                nearestIndex = i;
            }
        }

        currentNearestStopIndex = nearestIndex;
        currentNearestStopName = busStopNames.get(nearestIndex);

        Log.d(TAG, "Nearest stop: " + currentNearestStopName + " at distance: " + minDistance + "m");

        if (nearestStopMarker != null) {
            nearestStopMarker.remove();
        }

        String markerTitle;
        float markerColor;

        if (nearestIndex == 0) {
            markerTitle = "🟢 START: " + busStopNames.get(nearestIndex) + " (Bus approaching)";
            markerColor = BitmapDescriptorFactory.HUE_GREEN;
        } else if (nearestIndex == busStopPoints.size() - 1) {
            markerTitle = "🔴 END: " + busStopNames.get(nearestIndex) + " (Bus approaching)";
            markerColor = BitmapDescriptorFactory.HUE_RED;
        } else {
            markerTitle = "⭐ " + busStopNames.get(nearestIndex) + " (Next Stop)";
            markerColor = BitmapDescriptorFactory.HUE_YELLOW;
        }

        nearestStopMarker = mMap.addMarker(new MarkerOptions()
                .position(busStopPoints.get(nearestIndex))
                .title(markerTitle)
                .snippet("🚌 Bus is " + Math.round(minDistance) + " meters away")
                .icon(BitmapDescriptorFactory.defaultMarker(markerColor))
                .alpha(1.0f)
                .zIndex(5f));

        highlightNearestStopChip(nearestIndex);
    }

    private void highlightNearestStopChip(int nearestIndex) {

    }

    private void updateBusOnMap(LatLng latLng, String driverName) {
        if (mMap == null) return;
        if (busMarker == null) {
            busMarker = mMap.addMarker(new MarkerOptions()
                    .position(latLng)
                    .title("🚌 " + driverName)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE))
                    .zIndex(10f));
        } else {
            busMarker.setPosition(latLng);
            busMarker.setTitle("🚌 " + driverName);
        }

        // Show bus info in a snippet
        if (currentNearestStopName != null && !currentNearestStopName.isEmpty()) {
            busMarker.setSnippet("Heading to: " + currentNearestStopName);
            busMarker.showInfoWindow();
        }

        if (isTracking) mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 16));
    }

    private void showBusOnline(String driverName, String nextStop) {
        layoutBusInfo.setVisibility(View.VISIBLE);
        tvNoBus.setVisibility(View.GONE);
        tvBusStatus.setText("🚌 " + driverName + " is online");
        if (nextStop != null && !nextStop.equals("—")) {
            tvNextStop.setText("Next: " + nextStop);
        }
    }

    private void showBusOffline() {
        layoutBusInfo.setVisibility(View.GONE);
        tvNoBus.setVisibility(View.VISIBLE);
        if (busMarker != null) {
            busMarker.remove();
            busMarker = null;
        }
        if (nearestStopMarker != null) {
            nearestStopMarker.remove();
            nearestStopMarker = null;
        }
    }

    private void fitMapToRoute() {
        if (mMap == null || routePoints.isEmpty()) return;
        LatLngBounds.Builder b = new LatLngBounds.Builder();
        for (LatLng pt : routePoints) b.include(pt);
        mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 80));
    }

    private void clearMap() {
        if (mMap == null) return;
        if (routePolyline != null) {
            routePolyline.remove();
            routePolyline = null;
        }
        for (Marker m : stopMarkers) m.remove();
        stopMarkers.clear();
        if (busMarker != null) {
            busMarker.remove();
            busMarker = null;
        }
        if (nearestStopMarker != null) {
            nearestStopMarker.remove();
            nearestStopMarker = null;
        }
        llStopChips.removeAllViews();
        layoutBusInfo.setVisibility(View.GONE);
        tvNoBus.setVisibility(View.GONE);
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout", (d, w) -> {
                    stopPolling();
                    Intent intent = new Intent(this, LandingActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStopChipsWithEta(JSONArray etaArr) {
        llStopChips.removeAllViews();

        android.util.SparseArray<Integer> etaMap = new android.util.SparseArray<>();
        for (int i = 0; i < etaArr.length(); i++) {
            try {
                JSONObject obj = etaArr.getJSONObject(i);
                etaMap.put(obj.optInt("stop_index"), obj.optInt("eta_minutes", -1));
            } catch (JSONException e) {
                // skip
            }
        }

        for (int i = 0; i < busStopNames.size(); i++) {
            View chip = LayoutInflater.from(this).inflate(R.layout.item_stop_chip, llStopChips, false);
            TextView tv = chip.findViewById(R.id.tvStopLabel);

            // Base stop label
            String baseLabel;
            int bgColor;

            boolean isNearestStop = (i == currentNearestStopIndex);

            if (i == 0) {
                baseLabel = "🟢 " + busStopNames.get(i);
                bgColor = isNearestStop ? Color.parseColor("#FFD700") : Color.parseColor("#2E7D32"); // Gold for nearest
            } else if (i == busStopNames.size() - 1) {
                baseLabel = "🔴 " + busStopNames.get(i);
                bgColor = isNearestStop ? Color.parseColor("#FFD700") : Color.parseColor("#C62828"); // Gold for nearest
            } else {
                baseLabel = "🚏 " + busStopNames.get(i);
                bgColor = isNearestStop ? Color.parseColor("#FFD700") : Color.parseColor("#1565C0"); // Gold for nearest
            }

            if (isNearestStop) {
                baseLabel = "⭐ " + baseLabel + " ⭐";
            }

            int etaMins = etaMap.get(i, -1);
            if (etaMins >= 0) {
                baseLabel += " · " + etaMins + " min";
                if (isNearestStop && etaMins <= 2) {
                    baseLabel += " (Arriving soon!)";
                }
            }

            tv.setText(baseLabel);
            chip.setBackground(makeChipBg(bgColor));

            final int idx = i;
            chip.setOnClickListener(v ->
                    mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(busStopPoints.get(idx), 16)));

            llStopChips.addView(chip);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPolling();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (selectedRouteName != null) startPolling(selectedRouteName);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPolling();
        if (requestQueue != null) {
            requestQueue.cancelAll(TAG);
        }
    }
}

class RouteTrie {
    static class TrieNode {
        Map<Character, TrieNode> children = new HashMap<>();
        List<Integer> indices = new ArrayList<>();
    }
    private final TrieNode root = new TrieNode();
    void insert(String name, int index) {
        String lower = name.toLowerCase();
        TrieNode node = root;
        for (char c : lower.toCharArray()) {
            if (!node.children.containsKey(c)) {
                node.children.put(c, new TrieNode());
            }
            node = node.children.get(c);
            node.indices.add(index);
        }
    }

    List<Integer> search(String prefix) {
        if (prefix == null || prefix.isEmpty()) return null;
        String lower = prefix.toLowerCase().trim();
        TrieNode node = root;
        for (char c : lower.toCharArray()) {
            if (!node.children.containsKey(c)) return new ArrayList<>();
            node = node.children.get(c);
        }
        List<Integer> result = new ArrayList<>();
        for (int idx : node.indices) {
            if (!result.contains(idx)) result.add(idx);
        }
        return result;
    }
}