package com.example.saveher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

public class AddContactActivity extends AppCompatActivity {

    EditText etContactNumber;
    Button btnSaveContact;
    TextView tvCurrentContact;
    SharedPreferences sharedPreferences;

    DatabaseReference mDatabase;
    String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_contact);

        etContactNumber = findViewById(R.id.etContactNumber);
        btnSaveContact = findViewById(R.id.btnSave);


        sharedPreferences = getSharedPreferences("SaveHerPrefs", Context.MODE_PRIVATE);
        

        try {
            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
                // Explicitly use the URL provided by user
                mDatabase = FirebaseDatabase.getInstance("https://save-her-b07be-default-rtdb.firebaseio.com/").getReference("users").child(userId);
            } else {
                Toast.makeText(this, "Error: User not logged in!", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Firebase Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }



        btnSaveContact.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String phone = etContactNumber.getText().toString().trim();
                
                if(phone.isEmpty() || phone.length() < 11) {
                    etContactNumber.setError("Enter valid number");
                    return;
                }

                String currentList = sharedPreferences.getString("emergency_number", "");
                String[] numbers = currentList.split(",");


                int count = 0;
                for(String s : numbers) {
                    if(!s.isEmpty()) count++;
                }

                if (count >= 5) {
                    Toast.makeText(AddContactActivity.this, "Limit Reached! Max 5 contacts.", Toast.LENGTH_SHORT).show();
                    return;
                }
                

                if (currentList.contains(phone)) {
                    Toast.makeText(AddContactActivity.this, "Number already added!", Toast.LENGTH_SHORT).show();
                    return;
                }

                String newList = currentList.isEmpty() ? phone : currentList + "," + phone;


                SharedPreferences.Editor editor = sharedPreferences.edit();
                editor.putString("emergency_number", newList);
                editor.apply();


                if(mDatabase != null) {
                    mDatabase.child("emergency_contact").setValue(newList)
                            .addOnSuccessListener(aVoid -> Toast.makeText(AddContactActivity.this, "Synced to Cloud!", Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(AddContactActivity.this, "Cloud Sync Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                } else {
                    Toast.makeText(AddContactActivity.this, "Saved Locally Only (Not Logged In)", Toast.LENGTH_SHORT).show();
                }

                etContactNumber.setText("");
                Toast.makeText(AddContactActivity.this, "Contact Saved!", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
