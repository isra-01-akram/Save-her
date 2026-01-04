package com.example.saveher;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnSuccessListener;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 101;
    private FusedLocationProviderClient fusedLocationClient;
    private Button btnPanic, btnAddContact;
    private TextView btnLogout, btnViewContacts;
    

    private BroadcastReceiver shakeReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        btnPanic = findViewById(R.id.btnPanic);
        btnAddContact = findViewById(R.id.btnAddContact);
        

        btnLogout = findViewById(R.id.btnLogout);
        btnViewContacts = findViewById(R.id.btnViewContacts);


        checkAndRequestPermissions();

        // Start Shake Service
        Intent serviceIntent = new Intent(this, ShakeService.class);
        startService(serviceIntent);

        // Register Receiver for Shake Events
        shakeReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if ("SHAKE_DETECTED".equals(intent.getAction())) {
                    sendPanicMessage();
                }
            }
        };
        registerReceiver(shakeReceiver, new IntentFilter("SHAKE_DETECTED"));

        // Click Listeners
        btnLogout.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                FirebaseAuth.getInstance().signOut();
                startActivity(new Intent(MainActivity.this, LoginActivity.class));
                finish();
            }
        });

        btnViewContacts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showSavedContacts();
            }
        });

        btnPanic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendPanicMessage();
            }
        });

        btnAddContact.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(MainActivity.this, AddContactActivity.class));
            }
        });

        // Debug SMS Sending
        registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                switch (getResultCode()) {
                    case android.app.Activity.RESULT_OK:
                        Toast.makeText(context, "SMS Sent Successfully!", Toast.LENGTH_SHORT).show();
                        break;
                    case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                        Toast.makeText(context, "SMS Failed: Generic Failure (Check Balance/Sim)", Toast.LENGTH_LONG).show();
                        break;
                    case SmsManager.RESULT_ERROR_NO_SERVICE:
                        Toast.makeText(context, "SMS Failed: No Service", Toast.LENGTH_LONG).show();
                        break;
                    case SmsManager.RESULT_ERROR_RADIO_OFF:
                        Toast.makeText(context, "SMS Failed: Airplane Mode On", Toast.LENGTH_LONG).show();
                        break;
                }
            }
        }, new IntentFilter("SMS_SENT"));
    }

    private void checkAndRequestPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.SEND_SMS},
                    PERMISSION_REQUEST_CODE);
        }
    }

    private void sendPanicMessage() {
        Toast.makeText(this, "Panic Triggered! Processing...", Toast.LENGTH_SHORT).show();

        SharedPreferences prefs = getSharedPreferences("SaveHerPrefs", MODE_PRIVATE);
        String numberStr = prefs.getString("emergency_number", null);

        if (numberStr == null || numberStr.isEmpty()) {
            Toast.makeText(this, "Please set emergency contact first!", Toast.LENGTH_LONG).show();
            return;
        }
        
        final String[] numbers = numberStr.split(",");

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.SEND_SMS}, PERMISSION_REQUEST_CODE);
            return;
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        String fullMessage = "HELP! I am in danger!";
                        if (location != null) {
                            fullMessage += " Location: http://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude();
                        } else {
                            fullMessage += " (Location unavailable)";
                        }
                        
                        Toast.makeText(MainActivity.this, "Sending to " + numbers.length + " contacts...", Toast.LENGTH_LONG).show();
                        for(String num : numbers) {
                            if(!num.isEmpty()) sendSMS(num, fullMessage);
                        }
                        
                        // Try WhatsApp for first contact
                        if(numbers.length > 0 && !numbers[0].isEmpty()) {
                            sendWhatsApp(numbers[0], fullMessage);
                        }
                    }
                })
                .addOnFailureListener(this, new com.google.android.gms.tasks.OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        String msg = "HELP! I am in danger! (GPS Error)";
                        for(String num : numbers) {
                            if(!num.isEmpty()) sendSMS(num, msg);
                        }
                    }
                });
        } else {
            // No location permission, just send SMS
            String msg = "HELP! I am in danger! (No Location Perm)";
            for(String num : numbers) {
                if(!num.isEmpty()) sendSMS(num, msg);
            }
        }
    }

    private void sendSMS(String phoneNumber, String message) {
        try {
            SmsManager smsManager = SmsManager.getDefault();
            java.util.ArrayList<String> parts = smsManager.divideMessage(message);
            
            // Create PendingIntents for tracking status of EACH part
            java.util.ArrayList<android.app.PendingIntent> sentPIs = new java.util.ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                sentPIs.add(android.app.PendingIntent.getBroadcast(this, 0, new Intent("SMS_SENT"), android.app.PendingIntent.FLAG_IMMUTABLE));
            }
            
            if (parts.size() > 1) {
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, sentPIs, null);
            } else {
                smsManager.sendTextMessage(phoneNumber, null, message, sentPIs.get(0), null);
            }
            
            Toast.makeText(this, "Sending SMS to " + phoneNumber + "...", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "SMS Failed to Queue: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showSavedContacts() {
        SharedPreferences prefs = getSharedPreferences("SaveHerPrefs", MODE_PRIVATE);
        String numberStr = prefs.getString("emergency_number", "");
        
        if (numberStr.isEmpty()) {
            Toast.makeText(this, "No saved contacts.", Toast.LENGTH_SHORT).show();
            return;
        }

        final String[] numbers = numberStr.split(",");
        

        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        for(String n : numbers) {
            String clean = n.trim();
            if(!clean.isEmpty()) list.add(clean);
        }
        final String[] displayList = list.toArray(new String[0]);

        if (displayList.length == 0) {
             Toast.makeText(this, "No valid contacts found.", Toast.LENGTH_SHORT).show();
             return;
        }

        new android.app.AlertDialog.Builder(this)
            .setTitle("Manage Contacts")
            .setItems(displayList, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    final String selected = displayList[which];
                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Delete Contact")
                        .setMessage("Remove " + selected + "?")
                        .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                             @Override
                             public void onClick(android.content.DialogInterface dialog, int which) {
                                 deleteContact(selected);
                             }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                }
            })
            .setNeutralButton("Clear All", new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Clear All?")
                        .setMessage("Delete ALL emergency contacts?")
                        .setPositiveButton("Clear All", new android.content.DialogInterface.OnClickListener() {
                             @Override
                             public void onClick(android.content.DialogInterface dialog, int which) {
                                 getSharedPreferences("SaveHerPrefs", MODE_PRIVATE).edit().remove("emergency_number").apply();
                                 Toast.makeText(MainActivity.this, "All Contacts Cleared!", Toast.LENGTH_SHORT).show();
                                 try {
                                     String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
                                     com.google.firebase.database.FirebaseDatabase.getInstance().getReference("users")
                                         .child(uid).child("emergency_contact").removeValue();
                                 } catch (Exception e) {}
                             }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                }
            })
            .setPositiveButton("Close", null)
            .show();
    }

    private void deleteContact(String numberToRemove) {
         SharedPreferences prefs = getSharedPreferences("SaveHerPrefs", MODE_PRIVATE);
         String current = prefs.getString("emergency_number", "");
         String[] parts = current.split(",");
         StringBuilder sb = new StringBuilder();
         boolean first = true;
         for (String s : parts) {
             if (!s.trim().equals(numberToRemove)) {
                 if (!first) sb.append(",");
                 sb.append(s);
                 first = false;
             }
         }
         String newVal = sb.toString();
         prefs.edit().putString("emergency_number", newVal).apply();
         
         try {
             String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
             com.google.firebase.database.FirebaseDatabase.getInstance().getReference("users")
                 .child(uid).child("emergency_contact").setValue(newVal);
         } catch (Exception e) {}
         
         Toast.makeText(this, "Deleted " + numberToRemove, Toast.LENGTH_SHORT).show();

         if (!newVal.isEmpty()) {
             showSavedContacts();
         }
    }

    private void sendWhatsApp(String phoneNumber, String message) {
        try {
            // Helper method to format number slightly if needed, though usually user provided is used
            String url = "https://api.whatsapp.com/send?phone=" + phoneNumber + "&text=" + java.net.URLEncoder.encode(message, "UTF-8");
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setData(Uri.parse(url));
            i.setPackage("com.whatsapp"); // Target standard WhatsApp first
            startActivity(i);
        } catch (Exception e) {
            // If standard WhatsApp is not found (e.g. user only has Business or other), try generic
            try {
                String url = "https://api.whatsapp.com/send?phone=" + phoneNumber + "&text=" + java.net.URLEncoder.encode(message, "UTF-8");
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setData(Uri.parse(url));
                startActivity(i);
            } catch (Exception ex) {
                Toast.makeText(this, "WhatsApp not installed.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if(shakeReceiver != null) {
            unregisterReceiver(shakeReceiver);
        }
    }
}
