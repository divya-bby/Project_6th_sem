package com.example.sptt;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;

public class RoleSelectActivity extends AppCompatActivity {
    public static final String ROLE_ADMIN     = "admin";
    public static final String ROLE_DRIVER    = "driver";
    public static final String ROLE_PASSENGER = "passenger";
    public static final String EXTRA_ROLE     = "ROLE";

    private LinearLayout btnAdmin, btnDriver, btnPassenger;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_role_select);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Select Role");
        }

        btnAdmin     = findViewById(R.id.btnAdmin);
        btnDriver    = findViewById(R.id.btnDriver);
        btnPassenger = findViewById(R.id.btnPassenger);

        btnAdmin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLogin(ROLE_ADMIN);
            }
        });
        btnDriver.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLogin(ROLE_DRIVER);
            }
        });
        btnPassenger.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLogin(ROLE_PASSENGER);
            }
        });
    }
    private void openLogin(String role) {
        Intent intent = new Intent(RoleSelectActivity.this, LoginActivity.class);
        intent.putExtra(EXTRA_ROLE, role);
        startActivity(intent);
    }
}