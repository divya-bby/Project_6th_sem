package com.example.sptt;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.example.sptt.R;
import com.example.sptt.models.User;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * TestDataActivity - A developer/test screen to view all stored database records.
 *
 * Fetches user data from fetch_users.php and displays it in a RecyclerView.
 * Supports tab-switching between Admins, Drivers, and Passengers.
 */
public class TestDataActivity extends AppCompatActivity {

    private static final String BASE_URL = "http://192.168.1.67/smart_transport/";

    private RecyclerView recyclerView;
    private UserAdapter adapter;
    private List<User> userList = new ArrayList<>();
    private TextView tabAdmins, tabDrivers, tabPassengers, tvEmpty;
    private Button btnRefresh;
    private RequestQueue requestQueue;

    private String currentRole = "admin"; // Currently selected tab

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_test_data);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Database Viewer");
        }

        requestQueue = Volley.newRequestQueue(this);

        // Bind views
        recyclerView  = findViewById(R.id.recyclerView);
        tabAdmins     = findViewById(R.id.tabAdmins);
        tabDrivers    = findViewById(R.id.tabDrivers);
        tabPassengers = findViewById(R.id.tabPassengers);
        tvEmpty       = findViewById(R.id.tvEmpty);
        btnRefresh    = findViewById(R.id.btnRefresh);

        // Setup RecyclerView
        adapter = new UserAdapter(userList);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        // Tab click listeners
        tabAdmins.setOnClickListener(v -> {
            currentRole = "admin";
            updateTabUI(tabAdmins);
            fetchUsers("admin");
        });

        tabDrivers.setOnClickListener(v -> {
            currentRole = "driver";
            updateTabUI(tabDrivers);
            fetchUsers("driver");
        });

        tabPassengers.setOnClickListener(v -> {
            currentRole = "passenger";
            updateTabUI(tabPassengers);
            fetchUsers("passenger");
        });

        btnRefresh.setOnClickListener(v -> fetchUsers(currentRole));

        // Load admins by default on launch
        fetchUsers("admin");
    }

    /**
     * Sends a GET request to fetch_users.php with the selected role as a parameter.
     * Parses the JSON array response and updates the RecyclerView.
     *
     * @param role The role to fetch: "admin", "driver", or "passenger"
     */
    private void fetchUsers(String role) {
        String url = BASE_URL + "fetch_users.php?role=" + role;

        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        JSONArray jsonArray = new JSONArray(response);
                        List<User> list = new ArrayList<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            String extra = "";

                            // Build extra info based on role
                            if (role.equals("driver")) {
                                String license = obj.optString("license_number", "");
                                String vehicle = obj.optString("vehicle_number", "");
                                String route   = obj.optString("route", "");
                                extra = "License: " + license + " | Vehicle: " + vehicle + " | Route: " + route;
                            } else if (role.equals("passenger")) {
                                extra = "Address: " + obj.optString("address", "");
                            }

                            User user = new User(
                                    obj.optString("id"),
                                    obj.optString("full_name"),
                                    obj.optString("email"),
                                    obj.optString("phone"),
                                    extra,
                                    obj.optString("created_at"),
                                    role
                            );
                            list.add(user);
                        }

                        adapter.updateData(list);

                        // Show/hide empty state
                        if (list.isEmpty()) {
                            tvEmpty.setVisibility(View.VISIBLE);
                            recyclerView.setVisibility(View.GONE);
                            tvEmpty.setText("No " + role + "s registered yet.");
                        } else {
                            tvEmpty.setVisibility(View.GONE);
                            recyclerView.setVisibility(View.VISIBLE);
                        }

                    } catch (JSONException e) {
                        Toast.makeText(this, "Parse error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Network error: " + error.getMessage(), Toast.LENGTH_SHORT).show()
        );

        requestQueue.add(request);
    }

    /** Updates which tab appears selected visually */
    private void updateTabUI(TextView selectedTab) {
        TextView[] tabs = {tabAdmins, tabDrivers, tabPassengers};
        for (TextView tab : tabs) {
            if (tab == selectedTab) {
                tab.setBackgroundResource(R.drawable.tab_selected_bottom);
                tab.setTextColor(getColor(R.color.primary_blue));
                tab.setTypeface(null, Typeface.BOLD);
            } else {
                tab.setBackgroundResource(0);
                tab.setTextColor(getColor(R.color.text_gray));
                tab.setTypeface(null, Typeface.NORMAL);
            }
        }
    }
}