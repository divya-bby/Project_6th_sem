package com.example.sptt;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.textfield.TextInputEditText;
import com.example.sptt.AdminDashboardActivity;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;


public class LoginActivity extends AppCompatActivity {
   // private static final String BASE_URL = "http://192.168.1.67/smart_transport/";

    private String role;

    private TextView tvRoleTitle, tabLogin, tabRegister;
    private LinearLayout loginForm, registerForm, driverFields, passengerFields;
    private Button btnLogin, btnRegister;

    private TextInputEditText etLoginEmail, etLoginPassword;

    private TextInputEditText etRegName, etRegEmail, etRegPhone, etRegPassword;
    private TextInputEditText etLicense, etVehicle, etRoute;
    private TextInputEditText etAddress;

    private RequestQueue requestQueue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        role = getIntent().getStringExtra(RoleSelectActivity.EXTRA_ROLE);
        if (role == null) role = "passenger";

        requestQueue = Volley.newRequestQueue(this);

        tvRoleTitle    = findViewById(R.id.tvRoleTitle);
        tabLogin       = findViewById(R.id.tabLogin);
        tabRegister    = findViewById(R.id.tabRegister);
        loginForm      = findViewById(R.id.loginForm);
        registerForm   = findViewById(R.id.registerForm);
        driverFields   = findViewById(R.id.driverFields);
        passengerFields= findViewById(R.id.passengerFields);
        btnLogin       = findViewById(R.id.btnLogin);
        btnRegister    = findViewById(R.id.btnRegister);

        etLoginEmail    = findViewById(R.id.etLoginEmail);
        etLoginPassword = findViewById(R.id.etLoginPassword);
        etRegName       = findViewById(R.id.etRegName);
        etRegEmail      = findViewById(R.id.etRegEmail);
        etRegPhone      = findViewById(R.id.etRegPhone);
        etRegPassword   = findViewById(R.id.etRegPassword);
        etLicense       = findViewById(R.id.etLicense);
        etVehicle       = findViewById(R.id.etVehicle);
        etRoute         = findViewById(R.id.etRoute);
        etAddress       = findViewById(R.id.etAddress);

        String title = capitalize(role) + " Login";
        tvRoleTitle.setText(title);
        if (getSupportActionBar() != null) getSupportActionBar().setTitle(title);

        if (role.equals("driver")) {
            driverFields.setVisibility(View.VISIBLE);
        } else if (role.equals("passenger")) {
            passengerFields.setVisibility(View.VISIBLE);
        }

        tabLogin.setOnClickListener(v -> showLoginForm());
        tabRegister.setOnClickListener(v -> showRegisterForm());

        btnLogin.setOnClickListener(v -> attemptLogin());

        btnRegister.setOnClickListener(v -> attemptRegister());
    }

    private void showLoginForm() {
        loginForm.setVisibility(View.VISIBLE);
        registerForm.setVisibility(View.GONE);
        tabLogin.setBackgroundResource(R.drawable.tab_selected);
        tabLogin.setTextColor(getColor(R.color.primary_blue));
        tabLogin.setTypeface(null, android.graphics.Typeface.BOLD);
        tabRegister.setBackgroundResource(0);
        tabRegister.setTextColor(getColor(R.color.text_gray));
        tabRegister.setTypeface(null, android.graphics.Typeface.NORMAL);
    }
    private void showRegisterForm() {
        loginForm.setVisibility(View.GONE);
        registerForm.setVisibility(View.VISIBLE);
        tabRegister.setBackgroundResource(R.drawable.tab_selected);
        tabRegister.setTextColor(getColor(R.color.primary_blue));
        tabRegister.setTypeface(null, android.graphics.Typeface.BOLD);
        tabLogin.setBackgroundResource(0);
        tabLogin.setTextColor(getColor(R.color.text_gray));
        tabLogin.setTypeface(null, android.graphics.Typeface.NORMAL);
    }

    private void attemptLogin() {
        String email    = etLoginEmail.getText().toString().trim();
        String password = etLoginPassword.getText().toString().trim();

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show();
            return;
        }

        String url = Config.BASE_URL + "auth.php";

        StringRequest request = new StringRequest(Request.Method.POST, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.getBoolean("success")) {
                            String name  = json.optString("name", "User");
                            String roleR = json.optString("role", role);

                            Toast.makeText(this, "✅ Welcome, " + name + "!", Toast.LENGTH_SHORT).show();

                            if (roleR.equals("admin")) {
                                Intent intent = new Intent(LoginActivity.this, AdminDashboardActivity.class);
                                intent.putExtra("admin_name",  name);
                                intent.putExtra("admin_email", etLoginEmail.getText().toString().trim());
                                startActivity(intent);
                                finish();
                            } else if (roleR.equals("driver")) {
                                Intent intent = new Intent(LoginActivity.this, DriverDashboardActivity.class);
                                intent.putExtra("driver_id",      json.optString("id", ""));
                                intent.putExtra("driver_name",    name);
                                intent.putExtra("driver_email",   etLoginEmail.getText().toString().trim());
                                intent.putExtra("driver_route",   json.optString("route",          ""));
                                intent.putExtra("driver_vehicle", json.optString("vehicle_number", ""));
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);

                            }
                            else if (roleR.equals("passenger")) {
                                Intent intent = new Intent(LoginActivity.this, PassengerDashboardActivity.class);
                                intent.putExtra("passenger_name",  name);
                                intent.putExtra("passenger_email", etLoginEmail.getText().toString().trim());
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                            }
                        }
                        else {
                            Toast.makeText(this, "❌ " + json.getString("message"), Toast.LENGTH_SHORT).show();
                        }
                    } catch (JSONException e) {
                        Toast.makeText(this, "Response error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Network error: " + error.getMessage(), Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("action", "login");
                params.put("role",   role);
                params.put("email",  email);
                params.put("password", password);
                return params;
            }
        };
        requestQueue.add(request);
    }

    /**
     * Sends a POST request to auth.php with action=register
     * Includes all relevant fields based on the role.
     */
    private void attemptRegister() {
        String name     = etRegName.getText().toString().trim();
        String email    = etRegEmail.getText().toString().trim();
        String phone    = etRegPhone.getText().toString().trim();
        String password = etRegPassword.getText().toString().trim();

        if (name.isEmpty() || email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Name, email, and password are required", Toast.LENGTH_SHORT).show();
            return;
        }

        String url = Config.BASE_URL + "auth.php";

        // Collect role-specific fields
        final String license = (etLicense != null) ? etLicense.getText().toString().trim() : "";
        final String vehicle = (etVehicle != null) ? etVehicle.getText().toString().trim() : "";
        final String route   = (etRoute   != null) ? etRoute.getText().toString().trim()   : "";
        final String address = (etAddress != null) ? etAddress.getText().toString().trim() : "";

        StringRequest request = new StringRequest(Request.Method.POST, url,
                response -> {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (json.getBoolean("success")) {
                            Toast.makeText(this, "✅ " + json.getString("message"), Toast.LENGTH_LONG).show();
                            showLoginForm(); // Switch to login after successful registration
                        } else {
                            Toast.makeText(this, "❌ " + json.getString("message"), Toast.LENGTH_SHORT).show();
                        }
                    } catch (JSONException e) {
                        Toast.makeText(this, "Response error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> Toast.makeText(this, "Network error: " + error.getMessage(), Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("action",    "register");
                params.put("role",      role);
                params.put("full_name", name);
                params.put("email",     email);
                params.put("phone",     phone);
                params.put("password",  password);
                // Role-specific fields
                if (role.equals("driver")) {
                    params.put("license_number", license);
                    params.put("vehicle_number", vehicle);
                    params.put("route",          route);
                } else if (role.equals("passenger")) {
                    params.put("address", address);
                }
                return params;
            }
        };

        requestQueue.add(request);
    }

    /** Capitalizes the first letter of a string */
    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }
}