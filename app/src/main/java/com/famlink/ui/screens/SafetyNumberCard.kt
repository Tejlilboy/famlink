package com.famlink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.famlink.ui.components.MonoText
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType

/** 6 groups of 5 digits, shown as 2 rows of 3 so it's easy to read aloud. */
@Composable
fun SafetyNumberCard(groups: List<String>, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Fam.SecureBg)
            .border(1.dp, Fam.SecureBorder, shape)
            .padding(16.dp)
            .semantics { contentDescription = "Safety number " + groups.joinToString(", ") },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MonoText("SAFETY NUMBER", color = Fam.SecureText)
        groups.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                row.forEach { g -> Text(g, style = FamType.Mono.copy(fontSize = 22.sp, color = Fam.Text, letterSpacing = 1.sp)) }
            }
        }
    }
}
