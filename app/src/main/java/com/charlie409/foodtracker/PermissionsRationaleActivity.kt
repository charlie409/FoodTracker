package com.charlie409.foodtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.charlie409.foodtracker.ui.FoodTrackerTheme

class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FoodTrackerTheme {
                Text(
                    text = "FoodTracker writes the foods you log to Android Health Connect " +
                        "so another app can read your nutrition. It stores Nutrition records " +
                        "for meals and Hydration records when you log a drink. " +
                        "The app does not sell this data. Camera and microphone are used only " +
                        "when you choose photo, barcode, or voice logging.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
    }
}
