

        package com.example.sptt;

import static com.example.sptt.Config.BASE_URL;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.FragmentActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MapRouteActivity extends FragmentActivity implements OnMapReadyCallback {

    private static final String TAG = "MapRouteActivity";
   // private static final String BASE_URL = "http://192.168.1.67/smart_transport/";
    private static final String DIRECTIONS_API_KEY = "My_API_Key";

    private GoogleMap mMap;
    private RequestQueue requestQueue;

    // Route data
    private final List<LatLng> routePoints = new ArrayList<>();
    private final List<Boolean> isStop = new ArrayList<>();
    private final List<String> pointNames = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private Polyline routePolyline;

    // Store actual stop indices
    private final List<Integer> stopIndices = new ArrayList<>();

    // UI
    private TextView tvStopsCount, tvDistance, tvInstruction;
    private LinearLayout llStopsList;
    private TextInputEditText etRouteName;
    private Button btnToggleStopMode;

    // Mode
    private boolean isStopMode = false;
    private String editRouteId = null;
    private JSONArray savedStops = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map_route);

        requestQueue = Volley.newRequestQueue(this);
        editRouteId = getIntent().getStringExtra("route_id");

        // Bind UI
        tvStopsCount = findViewById(R.id.tvStopsCount);
        tvDistance = findViewById(R.id.tvDistance);
        tvInstruction = findViewById(R.id.tvInstruction);
        llStopsList = findViewById(R.id.llStopsList);
        etRouteName = findViewById(R.id.etRouteName);
        btnToggleStopMode = findViewById(R.id.btnToggleStopMode);

        if (editRouteId != null) {
            etRouteName.setText(getIntent().getStringExtra("route_name"));
            String stopsJson = getIntent().getStringExtra("stops_data");
            if (stopsJson != null) {
                try {
                    savedStops = new JSONArray(stopsJson);
                } catch (JSONException e) {
                    Log.e(TAG, "Error parsing stops data: " + e.getMessage());
                }
            }
        }

        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.mapFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSaveRoute).setOnClickListener(v -> saveRoute());
        findViewById(R.id.btnUndoStop).setOnClickListener(v -> undoLastPoint());
        findViewById(R.id.btnClearRoute).setOnClickListener(v -> confirmClear());

        btnToggleStopMode.setOnClickListener(v -> toggleMode());
        updateModeButton();
    }

    private void toggleMode() {
        isStopMode = !isStopMode;
        updateModeButton();
        updateInstruction();
    }

    private void updateModeButton() {
        if (isStopMode) {
            btnToggleStopMode.setText("MODE: Marking Stops");
            btnToggleStopMode.setBackgroundColor(Color.parseColor("#FFA000"));
        } else {
            btnToggleStopMode.setText("MODE: Drawing Route");
            btnToggleStopMode.setBackgroundColor(Color.parseColor("#1565C0"));
        }
    }

    @Override
    public void onMapReady(GoogleMap googleMap) {
        mMap = googleMap;
        LatLng defaultLocation = new LatLng(27.7172, 85.3240);
        mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 13));

        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.getUiSettings().setCompassEnabled(true);
        mMap.getUiSettings().setMyLocationButtonEnabled(true);

        mMap.setOnMapClickListener(latLng -> {
            if (isStopMode) {
                if (!routePoints.isEmpty()) {
                    showStopNameDialogForNearestPoint(latLng);
                } else {
                    Toast.makeText(this, "First add some route points in DRAWING mode", Toast.LENGTH_SHORT).show();
                }
            } else {
                addRoutePoint(latLng, null);
            }
        });

        mMap.setOnMarkerClickListener(marker -> {
            int index = markers.indexOf(marker);
            if (index >= 0) {
                showPointOptionsDialog(index);
            }
            return true;
        });

        if (editRouteId != null && savedStops != null) {
            loadExistingRoute();
        }
    }

    private void showStopNameDialogForNearestPoint(LatLng clickedPoint) {
        int nearestIndex = -1;
        double minDistance = Double.MAX_VALUE;
        double threshold = 0.0005;

        for (int i = 0; i < routePoints.size(); i++) {
            double distance = haversineDistance(routePoints.get(i), clickedPoint);
            if (distance < minDistance && distance < threshold) {
                minDistance = distance;
                nearestIndex = i;
            }
        }

        if (nearestIndex >= 0) {
            final int finalIndex = nearestIndex;
            View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_stop_name, null);
            EditText etStopName = dialogView.findViewById(R.id.etStopName);
            TextView tvCoordinates = dialogView.findViewById(R.id.tvCoordinates);

            tvCoordinates.setText("Lat: " + routePoints.get(nearestIndex).latitude + ", Lng: " + routePoints.get(nearestIndex).longitude);

            new AlertDialog.Builder(this)
                    .setTitle("Enter Stop Name")
                    .setView(dialogView)
                    .setPositiveButton("Save", (dialog, which) -> {
                        String stopName = etStopName.getText().toString().trim();
                        if (stopName.isEmpty()) {
                            int stopNum = getStopNumber(finalIndex) + 1;
                            stopName = "Stop " + stopNum;
                        }
                        markPointAsStop(finalIndex, stopName);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            Toast.makeText(this, "No nearby point found. Click closer to an existing point.", Toast.LENGTH_SHORT).show();
        }
    }

    private void markPointAsStop(int index, String stopName) {
        isStop.set(index, true);
        pointNames.set(index, stopName);

        markers.get(index).setIcon(
                BitmapDescriptorFactory.defaultMarker(getMarkerColor(index))
        );
        markers.get(index).setTitle(getMarkerTitle(index));
        markers.get(index).setSnippet(stopName);

        updateStopIndices();
        updateStopChips();
        updateInstruction();

        Toast.makeText(this, "Stop '" + stopName + "' marked at point " + (index + 1), Toast.LENGTH_SHORT).show();
    }

    private void loadExistingRoute() {
        try {
            clearAll();

            for (int i = 0; i < savedStops.length(); i++) {
                JSONObject stop = savedStops.getJSONObject(i);
                double lat = stop.getDouble("lat");
                double lng = stop.getDouble("lng");
                String name = stop.getString("name");
                boolean isStopPoint = stop.getBoolean("is_stop");

                LatLng point = new LatLng(lat, lng);
                routePoints.add(point);
                pointNames.add(name);
                isStop.add(isStopPoint);

                addMarkerForPoint(i, point, name);
            }

            updateStopIndices();
            drawRoute();
            updateStopChips();
            updateInstruction();
            updateDistanceDisplay();

        } catch (JSONException e) {
            Log.e(TAG, "Error loading route data: " + e.getMessage());
            Toast.makeText(this, "Error loading route data", Toast.LENGTH_SHORT).show();
        }
    }

    private void addMarkerForPoint(int index, LatLng point, String name) {
        float color = getMarkerColor(index);
        String title = getMarkerTitle(index);

        Marker marker = mMap.addMarker(new MarkerOptions()
                .position(point)
                .title(title)
                .snippet(name)
                .icon(BitmapDescriptorFactory.defaultMarker(color))
        );
        markers.add(marker);
    }

    private float getMarkerColor(int index) {
        if (isStop.get(index)) {
            if (index == 0 && isStop.get(0)) {
                return BitmapDescriptorFactory.HUE_GREEN;
            } else if (index == routePoints.size() - 1 && isStop.get(index)) {
                return BitmapDescriptorFactory.HUE_RED;
            } else {
                return BitmapDescriptorFactory.HUE_AZURE;
            }
        } else {
            return BitmapDescriptorFactory.HUE_VIOLET;
        }
    }

    private String getMarkerTitle(int index) {
        if (isStop.get(index)) {
            if (index == 0 && isStop.get(0)) {
                return "START STOP";
            } else if (index == routePoints.size() - 1 && isStop.get(index)) {
                return "END STOP";
            } else {
                return "STOP " + getStopNumber(index);
            }
        } else {
            return "Route Point " + (index + 1);
        }
    }

    private int getStopNumber(int index) {
        int stopCount = 0;
        for (int i = 0; i <= index; i++) {
            if (isStop.get(i)) stopCount++;
        }
        return stopCount;
    }

    private void updateStopIndices() {
        stopIndices.clear();
        for (int i = 0; i < isStop.size(); i++) {
            if (isStop.get(i)) {
                stopIndices.add(i);
            }
        }
    }

    private void addRoutePoint(LatLng latLng, String customName) {
        int pointNumber = routePoints.size() + 1;
        routePoints.add(latLng);
        isStop.add(false);

        String pointName;
        if (customName != null && !customName.isEmpty()) {
            pointName = customName;
        } else {
            pointName = String.format("Point %d (%.4f, %.4f)", pointNumber, latLng.latitude, latLng.longitude);
        }
        pointNames.add(pointName);

        Marker marker = mMap.addMarker(new MarkerOptions()
                .position(latLng)
                .title("Route Point " + pointNumber)
                .snippet(pointName)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET))
        );
        markers.add(marker);

        drawRoute();
        updateStopChips();
        updateInstruction();
    }

    private void drawRoute() {
        if (routePolyline != null) {
            routePolyline.remove();
        }
        if (routePoints.size() < 2) return;
        drawStraightPolyline();
    }

    private void drawStraightPolyline() {
        PolylineOptions options = new PolylineOptions()
                .color(Color.parseColor("#1565C0"))
                .width(8f)
                .geodesic(true);

        for (LatLng point : routePoints) {
            options.add(point);
        }

        routePolyline = mMap.addPolyline(options);
        updateDistanceDisplay();
    }

    private void undoLastPoint() {
        if (routePoints.isEmpty()) {
            Toast.makeText(this, "No points to undo", Toast.LENGTH_SHORT).show();
            return;
        }
        int last = routePoints.size() - 1;
        routePoints.remove(last);
        isStop.remove(last);
        pointNames.remove(last);
        markers.get(last).remove();
        markers.remove(last);

        updateStopIndices();
        drawRoute();
        updateStopChips();
        updateInstruction();
        updateDistanceDisplay();
    }

    private void showPointOptionsDialog(int index) {
        String[] options;
        if (isStop.get(index)) {
            options = new String[]{"Remove point", "Edit stop name", "Unmark as stop"};
        } else {
            options = new String[]{"Remove point", "Mark as stop"};
        }

        final int finalIndex = index;

        new AlertDialog.Builder(this)
                .setTitle("Point " + (index + 1) + ": " + pointNames.get(index))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        removePoint(finalIndex);
                    } else if (which == 1 && isStop.get(finalIndex)) {
                        showEditStopNameDialog(finalIndex);
                    } else if ((which == 1 && !isStop.get(finalIndex)) || (which == 2 && isStop.get(finalIndex))) {
                        if (!isStop.get(finalIndex)) {
                            showStopNameForExistingPoint(finalIndex);
                        } else {
                            isStop.set(finalIndex, false);
                            pointNames.set(finalIndex, "Point " + (finalIndex + 1) + " (" +
                                    String.format("%.4f", routePoints.get(finalIndex).latitude) + ", " +
                                    String.format("%.4f", routePoints.get(finalIndex).longitude) + ")");
                            markers.get(finalIndex).setIcon(
                                    BitmapDescriptorFactory.defaultMarker(getMarkerColor(finalIndex))
                            );
                            markers.get(finalIndex).setTitle(getMarkerTitle(finalIndex));
                            markers.get(finalIndex).setSnippet(pointNames.get(finalIndex));
                            updateStopIndices();
                            updateStopChips();
                            updateInstruction();
                            Toast.makeText(this, "Unmarked as stop", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private void showEditStopNameDialog(int index) {
        final int finalIndex = index;
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_stop_name, null);
        EditText etStopName = dialogView.findViewById(R.id.etStopName);
        TextView tvCoordinates = dialogView.findViewById(R.id.tvCoordinates);

        etStopName.setText(pointNames.get(index));
        tvCoordinates.setText("Lat: " + routePoints.get(index).latitude + ", Lng: " + routePoints.get(index).longitude);

        new AlertDialog.Builder(this)
                .setTitle("Edit Stop Name")
                .setView(dialogView)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = etStopName.getText().toString().trim();
                    if (newName.isEmpty()) {
                        newName = "Stop " + (getStopNumber(finalIndex) + 1);
                    }
                    pointNames.set(finalIndex, newName);
                    markers.get(finalIndex).setSnippet(newName);
                    markers.get(finalIndex).setTitle(getMarkerTitle(finalIndex));
                    updateStopChips();
                    Toast.makeText(this, "Stop name updated to: " + newName, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showStopNameForExistingPoint(int index) {
        final int finalIndex = index;
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_stop_name, null);
        EditText etStopName = dialogView.findViewById(R.id.etStopName);
        TextView tvCoordinates = dialogView.findViewById(R.id.tvCoordinates);

        tvCoordinates.setText("Lat: " + routePoints.get(index).latitude + ", Lng: " + routePoints.get(index).longitude);

        new AlertDialog.Builder(this)
                .setTitle("Enter Stop Name")
                .setView(dialogView)
                .setPositiveButton("Save", (dialog, which) -> {
                    String stopName = etStopName.getText().toString().trim();
                    if (stopName.isEmpty()) {
                        stopName = "Stop " + (getStopNumber(finalIndex) + 1);
                    }
                    isStop.set(finalIndex, true);
                    pointNames.set(finalIndex, stopName);
                    markers.get(finalIndex).setIcon(
                            BitmapDescriptorFactory.defaultMarker(getMarkerColor(finalIndex))
                    );
                    markers.get(finalIndex).setTitle(getMarkerTitle(finalIndex));
                    markers.get(finalIndex).setSnippet(stopName);
                    updateStopIndices();
                    updateStopChips();
                    updateInstruction();
                    Toast.makeText(this, "Stop '" + stopName + "' marked", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void removePoint(int index) {
        markers.get(index).remove();
        markers.remove(index);
        routePoints.remove(index);
        isStop.remove(index);
        pointNames.remove(index);

        updateStopIndices();
        drawRoute();
        updateStopChips();
        updateInstruction();
        updateDistanceDisplay();
    }

    private void confirmClear() {
        if (routePoints.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Clear Route?")
                .setMessage("This will remove all points from the map.")
                .setPositiveButton("Clear", (d, w) -> clearAll())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearAll() {
        for (Marker m : markers) m.remove();
        markers.clear();
        routePoints.clear();
        isStop.clear();
        pointNames.clear();
        stopIndices.clear();
        if (routePolyline != null) {
            routePolyline.remove();
            routePolyline = null;
        }
        updateStopChips();
        updateInstruction();
        tvDistance.setText("📏 0.0 km");
        tvStopsCount.setText("📍 Stops: 0");
    }

    private void updateStopChips() {
        llStopsList.removeAllViews();

        int actualStopCount = 0;
        for (boolean stop : isStop) {
            if (stop) actualStopCount++;
        }
        tvStopsCount.setText("📍 Stops: " + actualStopCount + " (Total points: " + routePoints.size() + ")");

        for (int i = 0; i < isStop.size(); i++) {
            if (isStop.get(i)) {
                View chip = LayoutInflater.from(this).inflate(R.layout.item_stop_chip, llStopsList, false);
                TextView tvLabel = chip.findViewById(R.id.tvStopLabel);

                String label;
                int bgColor;
                if (i == 0 && isStop.get(0)) {
                    label = "🟢 START: " + pointNames.get(i);
                    bgColor = Color.parseColor("#2E7D32");
                } else if (i == routePoints.size() - 1 && isStop.get(i) && actualStopCount > 1) {
                    label = "🔴 END: " + pointNames.get(i);
                    bgColor = Color.parseColor("#C62828");
                } else {
                    label = "🔵 " + pointNames.get(i);
                    bgColor = Color.parseColor("#1565C0");
                }

                tvLabel.setText(label);
                chip.setBackground(getChipBackground(bgColor));
                llStopsList.addView(chip);
            }
        }
    }

    private void updateInstruction() {
        if (isStopMode) {
            tvInstruction.setText("🟣 STOP MODE: Tap near a route point to mark/unmark as stop");
        } else {
            if (routePoints.isEmpty()) {
                tvInstruction.setText("✏️ DRAWING MODE: Tap map to add route points");
            } else {
                tvInstruction.setText("✏️ " + routePoints.size() + " points added. Switch to STOP MODE to mark stops.");
            }
        }
    }

    private void updateDistanceDisplay() {
        double totalKm = 0;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            totalKm += haversineDistance(routePoints.get(i), routePoints.get(i + 1));
        }
        tvDistance.setText(String.format("📏 %.1f km (total route)", totalKm));
    }

    private int calculateStopCount() {
        int count = 0;
        for (boolean stop : isStop) {
            if (stop) count++;
        }
        return count;
    }

    private void saveRoute() {
        String routeName = etRouteName.getText().toString().trim();

        if (routeName.isEmpty()) {
            Toast.makeText(this, "Please enter a route name", Toast.LENGTH_SHORT).show();
            return;
        }

        int stopCount = calculateStopCount();

        if (stopCount < 2) {
            Toast.makeText(this, "Please mark at least 2 stops (Start and End)", Toast.LENGTH_SHORT).show();
            return;
        }

        if (routePoints.isEmpty() || !isStop.get(0)) {
            Toast.makeText(this, "First point must be a stop (START)", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!isStop.get(isStop.size() - 1)) {
            Toast.makeText(this, "Last point must be a stop (END)", Toast.LENGTH_SHORT).show();
            return;
        }

        JSONArray stopsJson = new JSONArray();
        for (int i = 0; i < routePoints.size(); i++) {
            JSONObject stop = new JSONObject();
            try {
                stop.put("index", i);
                stop.put("name", pointNames.get(i));
                stop.put("lat", routePoints.get(i).latitude);
                stop.put("lng", routePoints.get(i).longitude);
                stop.put("is_stop", isStop.get(i));
                stop.put("stop_number", isStop.get(i) ? getStopNumber(i) : -1);
            } catch (JSONException e) {
                Log.e(TAG, "Error creating JSON: " + e.getMessage());
            }
            stopsJson.put(stop);
        }

        double totalKm = 0;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            totalKm += haversineDistance(routePoints.get(i), routePoints.get(i + 1));
        }

        String startPoint = pointNames.get(0);
        String endPoint = pointNames.get(isStop.size() - 1);

        final String stopsStr = stopsJson.toString();
        final String distanceStr = String.format("%.2f", totalKm);

        final String finalEditRouteId = editRouteId;
        final String action = (finalEditRouteId != null) ? "update_route" : "add_route";
        final int finalStopCount = stopCount;
        final int totalPoints = routePoints.size();

        String url = Config.BASE_URL + "admin_api.php";

        StringRequest req = new StringRequest(Request.Method.POST, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.getBoolean("success")) {
                            Toast.makeText(this, "✅ Route saved successfully!", Toast.LENGTH_LONG).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            Toast.makeText(this, "❌ " + json.getString("message"), Toast.LENGTH_SHORT).show();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Error parsing response: " + e.getMessage());
                        Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    Log.e(TAG, "Network error: " + error.getMessage());
                    Toast.makeText(this, "Network error: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("action", action);
                p.put("name", routeName);
                p.put("start", startPoint);
                p.put("end", endPoint);
                p.put("stops", stopsStr);
                p.put("distance", distanceStr);
                p.put("total_points", String.valueOf(totalPoints));
                p.put("stop_count", String.valueOf(finalStopCount));
                if (finalEditRouteId != null) p.put("id", finalEditRouteId);
                return p;
            }
        };
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private double haversineDistance(LatLng a, LatLng b) {
        final int R = 6371;
        double dLat = Math.toRadians(b.latitude - a.latitude);
        double dLon = Math.toRadians(b.longitude - a.longitude);
        double x = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a.latitude))
                * Math.cos(Math.toRadians(b.latitude))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(x), Math.sqrt(1 - x));
        return R * c;
    }

    private GradientDrawable getChipBackground(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(40f);
        shape.setColor(color);
        return shape;
    }
}