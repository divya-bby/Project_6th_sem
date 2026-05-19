package com.example.sptt;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.FragmentActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DriverDashboardActivity extends FragmentActivity implements OnMapReadyCallback {

    private static final String TAG = "DriverDashboard";
    private static final int LOCATION_PERMISSION_REQUEST = 1001;
    private static final int LOCATION_UPDATE_INTERVAL = 5000;

    // Driver info
    private String driverId, driverName, driverEmail, assignedRoute, vehicleNo;

    // Map
    private GoogleMap mMap;
    private Marker busMarker;
    private Polyline routePolyline;
    private List<Marker> stopMarkers = new ArrayList<>();

    // Route data
    private List<LatLng> routePoints = new ArrayList<>();
    private List<LatLng> busStopPoints = new ArrayList<>();
    private List<String> busStopNames = new ArrayList<>();


    private int currentTargetStopIndex = 0;
    private boolean[] visitedStops;           // Track which stops have been passed

    // Location
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private boolean isOnline = false;
    private boolean mapReady = false;
    private LatLng lastLatLng = null;

    // UI
    private TextView tvDriverName, tvAssignedRoute, tvVehicleNo,
            tvStatusBanner, tvNextStop, tvStopProgress;
    private Button btnToggleStatus, btnShowRoute, btnLogout;
    private android.widget.LinearLayout layoutNextStop;

    private RequestQueue requestQueue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_driver_dashboard);

        driverId = getIntent().getStringExtra("driver_id");
        driverName = getIntent().getStringExtra("driver_name");
        driverEmail = getIntent().getStringExtra("driver_email");
        assignedRoute = getIntent().getStringExtra("driver_route");
        vehicleNo = getIntent().getStringExtra("driver_vehicle");

        requestQueue = Volley.newRequestQueue(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        bindViews();
        setupButtons();
        setupLocationCallback();

        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.driverMapFragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        if (assignedRoute != null && !assignedRoute.isEmpty()) {
            fetchAssignedRoute(assignedRoute);
        }
    }

    private void bindViews() {
        tvDriverName = findViewById(R.id.tvDriverName);
        tvAssignedRoute = findViewById(R.id.tvAssignedRoute);
        tvVehicleNo = findViewById(R.id.tvVehicleNo);
        tvStatusBanner = findViewById(R.id.tvStatusBanner);
        tvNextStop = findViewById(R.id.tvNextStop);
        tvStopProgress = findViewById(R.id.tvStopProgress);
        btnToggleStatus = findViewById(R.id.btnToggleStatus);
        btnShowRoute = findViewById(R.id.btnShowRoute);
        btnLogout = findViewById(R.id.btnLogout);
        layoutNextStop = findViewById(R.id.layoutNextStop);

        tvDriverName.setText("Welcome, " + (driverName != null ? driverName : "Driver"));
        tvAssignedRoute.setText(assignedRoute != null ? assignedRoute : "No route assigned");
        tvVehicleNo.setText(vehicleNo != null ? vehicleNo : "—");
    }

    private void setupButtons() {
        btnToggleStatus.setOnClickListener(v -> toggleOnlineStatus());

        btnShowRoute.setOnClickListener(v -> {
            if (!routePoints.isEmpty()) {
                fitMapToRoute();
            } else {
                Toast.makeText(this, "No route loaded yet", Toast.LENGTH_SHORT).show();
            }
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

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            mMap.setMyLocationEnabled(true);
        }
    }

    private void fetchAssignedRoute(String routeName) {
        String url = Config.BASE_URL + "driver_api.php?action=get_route_by_name&name=" + routeName;

        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.optBoolean("success", false)) {
                            JSONObject data = json.getJSONObject("data");
                            String stopsJson = data.optString("stops", "[]");
                            loadRouteFromJson(stopsJson);
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Route parse error: " + e.getMessage());
                    }
                },
                error -> Log.e(TAG, "Route fetch error: " + error.getMessage())
        );
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private void loadRouteFromJson(String stopsJson) {
        try {
            JSONArray arr = new JSONArray(stopsJson);
            routePoints.clear();
            busStopPoints.clear();
            busStopNames.clear();

            for (int i = 0; i < arr.length(); i++) {
                JSONObject pt = arr.getJSONObject(i);
                LatLng latLng = new LatLng(pt.getDouble("lat"), pt.getDouble("lng"));
                boolean isStop = pt.optBoolean("is_stop", false);
                String name = pt.optString("name", "Stop " + i);

                routePoints.add(latLng);

                if (isStop) {
                    busStopPoints.add(latLng);
                    busStopNames.add(name);
                }
            }

            // ✅ Initialize visitedStops array
            visitedStops = new boolean[busStopPoints.size()];
            for (int i = 0; i < visitedStops.length; i++) {
                visitedStops[i] = false;
            }
            currentTargetStopIndex = 0;  // Start heading to first stop

            if (mapReady) {
                drawRouteOnMap();
            } else {
                new Handler().postDelayed(() -> {
                    if (mapReady) drawRouteOnMap();
                }, 1000);
            }

        } catch (JSONException e) {
            Log.e(TAG, "JSON parse error: " + e.getMessage());
        }
    }

    private void drawRouteOnMap() {
        if (mMap == null || routePoints.isEmpty()) return;

        if (routePolyline != null) routePolyline.remove();
        routePolyline = mMap.addPolyline(new PolylineOptions()
                .addAll(routePoints)
                .color(Color.parseColor("#1565C0"))
                .width(7f)
                .geodesic(true));

        for (Marker m : stopMarkers) m.remove();
        stopMarkers.clear();

        for (int i = 0; i < busStopPoints.size(); i++) {
            float color;
            String title;
            if (i == 0) {
                color = BitmapDescriptorFactory.HUE_GREEN;
                title = "🟢 START: " + busStopNames.get(i);
            } else if (i == busStopPoints.size() - 1) {
                color = BitmapDescriptorFactory.HUE_RED;
                title = "🔴 END: " + busStopNames.get(i);
            } else {
                color = BitmapDescriptorFactory.HUE_AZURE;
                title = "🚏 " + busStopNames.get(i);
            }

            Marker m = mMap.addMarker(new MarkerOptions()
                    .position(busStopPoints.get(i))
                    .title(title)
                    .icon(BitmapDescriptorFactory.defaultMarker(color)));
            stopMarkers.add(m);
        }

        updateNextStopUI();
        fitMapToRoute();
    }

    private void fitMapToRoute() {
        if (routePoints.isEmpty()) return;
        LatLngBounds.Builder builder = new LatLngBounds.Builder();
        for (LatLng pt : routePoints) builder.include(pt);
        mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80));
    }

    private void toggleOnlineStatus() {
        if (!isOnline) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                        LOCATION_PERMISSION_REQUEST);
                return;
            }
            goOnline();
        } else {
            goOffline();
        }
    }

    private void goOnline() {
        isOnline = true;
        btnToggleStatus.setText("Go Offline");
        tvStatusBanner.setText("🟢 ONLINE — Sharing live location");
        tvStatusBanner.setBackgroundColor(Color.parseColor("#2E7D32"));
        tvStatusBanner.setTextColor(Color.WHITE);
        layoutNextStop.setVisibility(android.view.View.VISIBLE);

        startLocationUpdates();
        updateDriverStatusOnServer("online");
        Toast.makeText(this, "✅ You are now ONLINE", Toast.LENGTH_SHORT).show();
    }

    private void goOffline() {
        isOnline = false;
        btnToggleStatus.setText("Go Online");
        tvStatusBanner.setText("🔴 OFFLINE — Tap 'Go Online' to start your shift");
        tvStatusBanner.setBackgroundColor(Color.parseColor("#FFCC02"));
        tvStatusBanner.setTextColor(Color.parseColor("#333333"));
        layoutNextStop.setVisibility(android.view.View.GONE);

        stopLocationUpdates();
        updateDriverStatusOnServer("offline");
        Toast.makeText(this, "You are now OFFLINE", Toast.LENGTH_SHORT).show();
    }

    private void setupLocationCallback() {
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location location = result.getLastLocation();
                if (location != null) {
                    LatLng latLng = new LatLng(location.getLatitude(), location.getLongitude());
                    lastLatLng = latLng;
                    onLocationUpdated(latLng);
                }
            }
        };
    }

    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, LOCATION_UPDATE_INTERVAL)
                .setMinUpdateIntervalMillis(3000)
                .build();

        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, null);
    }

    private void stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback);
        if (busMarker != null) {
            busMarker.remove();
            busMarker = null;
        }
    }

    private void onLocationUpdated(LatLng latLng) {
        Log.d("DRIVER", "📍 Location update received: " + latLng.latitude + ", " + latLng.longitude);
        Log.d("DRIVER", "isOnline = " + isOnline);

        // Move bus marker
        if (busMarker == null) {
            busMarker = mMap.addMarker(new MarkerOptions()
                    .position(latLng)
                    .title("🚌 " + (driverName != null ? driverName : "Bus"))
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE))
                    .zIndex(10f));
        } else {
            busMarker.setPosition(latLng);
        }

        // Smooth camera follow
        mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15));

        // Only upload if online
        if (isOnline) {
            Log.d("DRIVER", "Uploading to server...");
            uploadLocationToServer(latLng);
        } else {
            Log.d("DRIVER", "Not online, skipping upload");
        }

        // ✅ FIXED: Update which stop we're heading to
        updateTargetStop(latLng);
    }

    private void updateTargetStop(LatLng currentLocation) {
        if (busStopPoints.isEmpty() || currentTargetStopIndex >= busStopPoints.size()) return;

        // Get current target stop location
        LatLng targetStop = busStopPoints.get(currentTargetStopIndex);

        // Calculate distance to current target stop
        float[] distToTarget = new float[1];
        Location.distanceBetween(
                currentLocation.latitude, currentLocation.longitude,
                targetStop.latitude, targetStop.longitude,
                distToTarget
        );
        double distanceToTarget = distToTarget[0]; // meters

        Log.d("DRIVER", "Target stop: " + busStopNames.get(currentTargetStopIndex) +
                " | Distance: " + String.format("%.0f", distanceToTarget) + "m");

        // If we're within 20 meters of the target stop, mark it as visited and move to next
        if (distanceToTarget < 20 && currentTargetStopIndex < busStopPoints.size() - 1) {
            visitedStops[currentTargetStopIndex] = true;
            currentTargetStopIndex++;
            Log.d("DRIVER", "✅ Passed stop! Now heading to: " + busStopNames.get(currentTargetStopIndex));
            updateNextStopUI();
        }

        // This handles cases where GPS jumps over the stop
        if (currentTargetStopIndex < busStopPoints.size() - 1) {
            LatLng nextStop = busStopPoints.get(currentTargetStopIndex + 1);
            float[] distToNext = new float[1];
            Location.distanceBetween(
                    currentLocation.latitude, currentLocation.longitude,
                    nextStop.latitude, nextStop.longitude,
                    distToNext
            );

            // If we're closer to the next stop than the current target, we passed it
            if (distToNext[0] < distanceToTarget - 10) {
                visitedStops[currentTargetStopIndex] = true;
                currentTargetStopIndex++;
                Log.d("DRIVER", "⚠️ Passed stop (by distance check). Now heading to: " +
                        (currentTargetStopIndex < busStopPoints.size() ? busStopNames.get(currentTargetStopIndex) : "END"));
                updateNextStopUI();
            }
        }
    }

    private void updateNextStopUI() {
        if (busStopPoints.isEmpty()) return;

        if (currentTargetStopIndex < busStopPoints.size()) {
            int displayIndex = Math.min(currentTargetStopIndex, busStopPoints.size() - 1);
            tvNextStop.setText(busStopNames.get(displayIndex));
            tvStopProgress.setText((displayIndex + 1) + " / " + busStopPoints.size());
        } else {
            // All stops passed
            tvNextStop.setText("End of route");
            tvStopProgress.setText(busStopPoints.size() + " / " + busStopPoints.size());
        }
    }

    private void uploadLocationToServer(LatLng latLng) {
        Log.d("DRIVER", "uploadLocationToServer called");
        String url = Config.BASE_URL + "driver_api.php";

        // Send the current target stop index
        final int stopIndexToSend = Math.min(currentTargetStopIndex, busStopPoints.size() - 1);

        StringRequest req = new StringRequest(Request.Method.POST, url,
                response -> {
                    Log.d(TAG, "Location uploaded successfully: " + response);
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.optBoolean("success", false)) {
                            Log.d(TAG, "Server accepted location update");
                        } else {
                            Log.e(TAG, "Server rejected: " + json.optString("message"));
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Response parse error: " + e.getMessage());
                    }
                },
                error -> {
                    Log.e(TAG, "Upload error: " + error.getMessage());
                    if (error.networkResponse != null) {
                        Log.e(TAG, "Status code: " + error.networkResponse.statusCode);
                    }
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("action", "update_location");
                p.put("driver_id", driverId);
                p.put("lat", String.valueOf(latLng.latitude));
                p.put("lng", String.valueOf(latLng.longitude));
                p.put("route", assignedRoute != null ? assignedRoute : "");
                p.put("status", "online");
                p.put("stop_index", String.valueOf(stopIndexToSend));

                Log.d("DRIVER", "Sending params: " + p.toString());
                return p;
            }
        };
        req.setRetryPolicy(new DefaultRetryPolicy(5000, 0, 1f));
        requestQueue.add(req);
    }

    private void updateDriverStatusOnServer(String status) {
        String url = Config.BASE_URL + "driver_api.php";

        StringRequest req = new StringRequest(Request.Method.POST, url,
                response -> Log.d(TAG, "Status updated: " + status),
                error -> Log.e(TAG, "Status update error: " + error.getMessage())
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("action", "update_status");
                p.put("driver_id", driverId);
                p.put("status", status);
                return p;
            }
        };
        requestQueue.add(req);
    }

    private double distanceBetween(LatLng a, LatLng b) {
        float[] result = new float[1];
        Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, result);
        return result[0] / 1000.0;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                goOnline();
            } else {
                Toast.makeText(this, "Location permission required to go online", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout", (d, w) -> {
                    if (isOnline) goOffline();
                    Intent intent = new Intent(this, LandingActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLocationUpdates();
        if (isOnline) updateDriverStatusOnServer("offline");
    }
}