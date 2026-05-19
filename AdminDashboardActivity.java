package com.example.sptt;

import com.example.sptt.models.AdminItem;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminDashboardActivity extends AppCompatActivity
        implements AdminAdapter.OnItemActionListener {

   // private static final String BASE_URL = "http://192.168.1.67/smart_transport/";
    private static final int REQUEST_MAP_ROUTE = 101;

    // UI
    private androidx.drawerlayout.widget.DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private RecyclerView recyclerView;
    private TextView tvEmpty, tvDriverCount, tvPassengerCount, tvRouteCount;
    private TextView tabDrivers, tabPassengers, tabRoutes, tvAdminName;
    private EditText etSearch;
    private Button btnAddNew;

    // Data
    private AdminAdapter adapter;
    private List<AdminItem> fullList  = new ArrayList<>();
    private List<AdminItem> shownList = new ArrayList<>();

    private String currentTab = "drivers";
    private RequestQueue requestQueue;

    private String adminName  = "Admin";
    private String adminEmail = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_dashboard);

        adminName  = getIntent().getStringExtra("admin_name")  != null ? getIntent().getStringExtra("admin_name")  : "Admin";
        adminEmail = getIntent().getStringExtra("admin_email") != null ? getIntent().getStringExtra("admin_email") : "";

        requestQueue = Volley.newRequestQueue(this);
        bindViews();
        setupDrawer();
        setupRecyclerView();
        setupTabs();
        setupSearch();
        setupAddButton();
        updateNavHeader();

        loadData("drivers");
        loadCounts();
    }

    private void bindViews() {
        drawerLayout     = findViewById(R.id.drawerLayout);
        navigationView   = findViewById(R.id.navigationView);
        recyclerView     = findViewById(R.id.recyclerView);
        tvEmpty          = findViewById(R.id.tvEmpty);
        tvDriverCount    = findViewById(R.id.tvDriverCount);
        tvPassengerCount = findViewById(R.id.tvPassengerCount);
        tvRouteCount     = findViewById(R.id.tvRouteCount);
        tabDrivers       = findViewById(R.id.tabDrivers);
        tabPassengers    = findViewById(R.id.tabPassengers);
        tabRoutes        = findViewById(R.id.tabRoutes);
        tvAdminName      = findViewById(R.id.tvAdminName);
        etSearch         = findViewById(R.id.etSearch);
        btnAddNew        = findViewById(R.id.btnAddNew);

        tvAdminName.setText(adminName);
        findViewById(R.id.btnMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));
    }

    private void setupDrawer() {
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_drivers)         switchTab("drivers");
            else if (id == R.id.nav_passengers) switchTab("passengers");
            else if (id == R.id.nav_routes)     switchTab("routes");
            else if (id == R.id.nav_logout)     confirmLogout();
            drawerLayout.closeDrawer(GravityCompat.START);
            return true;
        });
    }

    private void updateNavHeader() {
        View header = navigationView.getHeaderView(0);
        if (header != null) {
            ((TextView) header.findViewById(R.id.navAdminName)).setText(adminName);
            ((TextView) header.findViewById(R.id.navAdminEmail)).setText(adminEmail);
        }
    }

    private void setupRecyclerView() {
        adapter = new AdminAdapter(shownList, this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);
    }

    private void setupTabs() {
        tabDrivers.setOnClickListener(v    -> switchTab("drivers"));
        tabPassengers.setOnClickListener(v -> switchTab("passengers"));
        tabRoutes.setOnClickListener(v     -> switchTab("routes"));
    }

    private void switchTab(String tab) {
        currentTab = tab;
        etSearch.setText("");

        int blue = getColor(R.color.primary_blue);
        int gray = getColor(R.color.text_gray);
        tabDrivers.setTextColor(tab.equals("drivers")       ? blue : gray);
        tabPassengers.setTextColor(tab.equals("passengers") ? blue : gray);
        tabRoutes.setTextColor(tab.equals("routes")         ? blue : gray);
        tabDrivers.setBackgroundResource(tab.equals("drivers")       ? R.drawable.tab_selected_bottom : 0);
        tabPassengers.setBackgroundResource(tab.equals("passengers") ? R.drawable.tab_selected_bottom : 0);
        tabRoutes.setBackgroundResource(tab.equals("routes")         ? R.drawable.tab_selected_bottom : 0);

        btnAddNew.setVisibility(tab.equals("passengers") ? View.GONE : View.VISIBLE);
        btnAddNew.setText(tab.equals("routes") ? "+ Route" : "+ Driver");

        loadData(tab);
    }

    private void setupSearch() {
        etSearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { filterList(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
    }

    private void filterList(String query) {
        shownList.clear();
        if (query.isEmpty()) {
            shownList.addAll(fullList);
        } else {
            String q = query.toLowerCase();
            for (AdminItem item : fullList) {
                if (item.getName().toLowerCase().contains(q)
                        || item.getEmail().toLowerCase().contains(q)
                        || item.getDetail1().toLowerCase().contains(q)
                        || item.getDetail2().toLowerCase().contains(q)) {
                    shownList.add(item);
                }
            }
        }
        adapter.notifyDataSetChanged();
        tvEmpty.setVisibility(shownList.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(shownList.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void setupAddButton() {
        btnAddNew.setOnClickListener(v -> {
            if (currentTab.equals("drivers")) {
                showAddDriverDialog(null);
            } else if (currentTab.equals("routes")) {
                // Open map — new route, no existing data
                Intent intent = new Intent(this, MapRouteActivity.class);
                startActivityForResult(intent, REQUEST_MAP_ROUTE);
            }
        });
    }


    //  LOAD DATA
    private void loadData(String type) {
        String url = Config.BASE_URL + "admin_api.php?action=get_" + type;

        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        fullList.clear();
                        JSONArray arr = new JSONArray(response);

                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject obj = arr.getJSONObject(i);
                            AdminItem item;

                            if (type.equals("drivers")) {
                                item = new AdminItem(
                                        obj.optString("id"),
                                        obj.optString("full_name"),
                                        obj.optString("email"),
                                        "📞 " + obj.optString("phone"),
                                        "🚌 " + obj.optString("route"),
                                        "🪪 " + obj.optString("license_number") + "  |  🚗 " + obj.optString("vehicle_number"),
                                        "driver"
                                );
                            } else if (type.equals("passengers")) {
                                item = new AdminItem(
                                        obj.optString("id"),
                                        obj.optString("full_name"),
                                        obj.optString("email"),
                                        "📞 " + obj.optString("phone"),
                                        "🏠 " + obj.optString("address"),
                                        "📅 Joined: " + obj.optString("created_at"),
                                        "passenger"
                                );
                            } else {
                                // Routes — store stops JSON in detail3 for edit mode access
                                item = new AdminItem(
                                        obj.optString("id"),
                                        obj.optString("route_name"),
                                        obj.optString("start_point") + " → " + obj.optString("end_point"),
                                        "🚏 Stops: " + obj.optString("stop_count"),
                                        "📏 " + obj.optString("distance_km") + " km",
                                        obj.optString("stops"), // kept for edit mode but NOT displayed
                                        "route"
                                );
                            }
                            fullList.add(item);
                        }

                        shownList.clear();
                        shownList.addAll(fullList);
                        adapter.notifyDataSetChanged();

                        tvEmpty.setVisibility(fullList.isEmpty() ? View.VISIBLE : View.GONE);
                        recyclerView.setVisibility(fullList.isEmpty() ? View.GONE : View.VISIBLE);
                        if (fullList.isEmpty()) tvEmpty.setText("No " + type + " found.");

                    } catch (JSONException e) {
                        Toast.makeText(this, "Parse error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Load error", Toast.LENGTH_SHORT).show()
        );
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private void loadCounts() {
        String url = Config.BASE_URL + "admin_api.php?action=get_counts";
        StringRequest req = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONObject obj = new JSONObject(response);
                        tvDriverCount.setText(obj.optString("drivers",    "0"));
                        tvPassengerCount.setText(obj.optString("passengers", "0"));
                        tvRouteCount.setText(obj.optString("routes",     "0"));
                    } catch (JSONException e) { /* ignore */ }
                },
                error -> { /* ignore */ }
        );
        requestQueue.add(req);
    }


    //  EDIT CALLBACKS
    @Override
    public void onEdit(AdminItem item) {
        if (item.getType().equals("driver")) {
            showAddDriverDialog(item);

        } else if (item.getType().equals("route")) {

            ProgressDialog progress = new ProgressDialog(this);
            progress.setMessage("Loading route data...");
            progress.setCancelable(false);
            progress.show();

            String url = Config.BASE_URL + "admin_api.php?action=get_route_details&id=" + item.getId();

            StringRequest req = new StringRequest(Request.Method.GET, url,
                    response -> {
                        progress.dismiss();
                        try {
                            JSONObject json = new JSONObject(response);

                            if (json.optBoolean("success", false)) {
                                JSONObject data = json.getJSONObject("data");

                                String routeId   = data.optString("id");
                                String routeName = data.optString("route_name");
                                String stopsJson = data.optString("stops", "[]");

                                // Open MapRouteActivity with full stops data
                                Intent intent = new Intent(this, MapRouteActivity.class);
                                intent.putExtra("route_id",   routeId);
                                intent.putExtra("route_name", routeName);
                                intent.putExtra("stops_data", stopsJson); // ← full JSON with all points
                                startActivityForResult(intent, REQUEST_MAP_ROUTE);

                            } else {
                                // Fallback: try using data already in the list item
                                String stopsJson = item.getDetail3(); // stored during loadData
                                if (stopsJson != null && !stopsJson.isEmpty() && !stopsJson.equals("route")) {
                                    Intent intent = new Intent(this, MapRouteActivity.class);
                                    intent.putExtra("route_id",   item.getId());
                                    intent.putExtra("route_name", item.getName());
                                    intent.putExtra("stops_data", stopsJson);
                                    startActivityForResult(intent, REQUEST_MAP_ROUTE);
                                } else {
                                    Toast.makeText(this, "Could not load route details", Toast.LENGTH_SHORT).show();
                                }
                            }

                        } catch (JSONException e) {
                            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    },
                    error -> {
                        progress.dismiss();
                        // Fallback: use locally stored stops JSON
                        String stopsJson = item.getDetail3();
                        if (stopsJson != null && !stopsJson.isEmpty()) {
                            Intent intent = new Intent(this, MapRouteActivity.class);
                            intent.putExtra("route_id",   item.getId());
                            intent.putExtra("route_name", item.getName());
                            intent.putExtra("stops_data", stopsJson);
                            startActivityForResult(intent, REQUEST_MAP_ROUTE);
                        } else {
                            Toast.makeText(this, "Network error loading route", Toast.LENGTH_SHORT).show();
                        }
                    }
            );
            req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
            requestQueue.add(req);
        }
    }

    @Override
    public void onDelete(AdminItem item) {
        new AlertDialog.Builder(this)
                .setTitle("Confirm Delete")
                .setMessage("Are you sure you want to delete \"" + item.getName() + "\"?")
                .setPositiveButton("Delete", (d, w) -> {
                    if (item.getType().equals("driver"))     deleteItem("delete_driver", item.getId());
                    else if (item.getType().equals("route")) deleteItem("delete_route",  item.getId());
                    else Toast.makeText(this, "Passengers cannot be deleted here", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    //  RESULT FROM MAP ACTIVITY

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_MAP_ROUTE && resultCode == RESULT_OK) {
            loadData("routes");
            loadCounts();
        }
    }

    //  ADD / EDIT DRIVER DIALOG

    private void showAddDriverDialog(AdminItem existingItem) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_driver, null);

        com.google.android.material.textfield.TextInputEditText
                etName     = dialogView.findViewById(R.id.etDriverName),
                etEmail    = dialogView.findViewById(R.id.etDriverEmail),
                etPhone    = dialogView.findViewById(R.id.etDriverPhone),
                etLicense  = dialogView.findViewById(R.id.etDriverLicense),
                etVehicle  = dialogView.findViewById(R.id.etDriverVehicle),
                etRoute    = dialogView.findViewById(R.id.etDriverRoute),
                etPassword = dialogView.findViewById(R.id.etDriverPassword);

        View layoutPassword = dialogView.findViewById(R.id.layoutPassword);
        boolean isEdit = (existingItem != null);

        if (isEdit) {
            etName.setText(existingItem.getName());
            etEmail.setText(existingItem.getEmail());
            layoutPassword.setVisibility(View.GONE);
        }

        new AlertDialog.Builder(this)
                .setTitle(isEdit ? "Edit Driver" : "Add New Driver")
                .setView(dialogView)
                .setPositiveButton(isEdit ? "Update" : "Add", (dialog, which) -> {
                    String name    = etName.getText().toString().trim();
                    String email   = etEmail.getText().toString().trim();
                    String phone   = etPhone.getText().toString().trim();
                    String license = etLicense.getText().toString().trim();
                    String vehicle = etVehicle.getText().toString().trim();
                    String route   = etRoute.getText().toString().trim();
                    String pass    = etPassword.getText().toString().trim();

                    if (name.isEmpty() || email.isEmpty()) {
                        Toast.makeText(this, "Name and email are required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (isEdit) updateDriver(existingItem.getId(), name, email, phone, license, vehicle, route);
                    else {
                        if (pass.isEmpty()) { Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show(); return; }
                        addDriver(name, email, phone, license, vehicle, route, pass);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    //  DRIVER API CALLS

    private void addDriver(String name, String email, String phone,
                           String license, String vehicle, String route, String pass) {
        postToApi("add_driver", name, email, phone, license, vehicle, route, pass, null);
    }

    private void updateDriver(String id, String name, String email, String phone,
                              String license, String vehicle, String route) {
        postToApi("update_driver", name, email, phone, license, vehicle, route, "", id);
    }

    private void postToApi(String action, String name, String email, String phone,
                           String license, String vehicle, String route, String pass, String id) {
        StringRequest req = new StringRequest(Request.Method.POST, Config.BASE_URL + "admin_api.php",
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        Toast.makeText(this,
                                json.getBoolean("success") ? "✅ " + json.getString("message") : "❌ " + json.getString("message"),
                                Toast.LENGTH_SHORT).show();
                        if (json.getBoolean("success")) { loadData(currentTab); loadCounts(); }
                    } catch (JSONException e) {
                        Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Network error", Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("action",   action);
                p.put("name",     name);
                p.put("email",    email);
                p.put("phone",    phone);
                p.put("license",  license);
                p.put("vehicle",  vehicle);
                p.put("route",    route);
                p.put("password", pass);
                if (id != null) p.put("id", id);
                return p;
            }
        };
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, 1f));
        requestQueue.add(req);
    }

    private void deleteItem(String action, String id) {
        StringRequest req = new StringRequest(Request.Method.POST, Config.BASE_URL + "admin_api.php",
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        Toast.makeText(this,
                                json.getBoolean("success") ? "✅ Deleted" : "❌ " + json.getString("message"),
                                Toast.LENGTH_SHORT).show();
                        if (json.getBoolean("success")) { loadData(currentTab); loadCounts(); }
                    } catch (JSONException e) { /* ignore */ }
                },
                error -> Toast.makeText(this, "Network error", Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("action", action);
                p.put("id",     id);
                return p;
            }
        };
        requestQueue.add(req);
    }

    //  LOGOUT

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout", (d, w) -> {
                    Intent intent = new Intent(this, LandingActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


}