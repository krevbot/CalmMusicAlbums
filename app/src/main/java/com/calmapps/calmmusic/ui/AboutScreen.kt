package com.calmapps.calmmusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmapps.calmmusic.BuildConfig
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.lazy.LazyColumnMMD
import com.mudita.mmd.components.text.TextMMD

@Composable
fun AboutScreen() {
    LazyColumnMMD(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                TextMMD(
                    text = "CalmMusic Albums",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextMMD(
                    text = "An E-ink-friendly music library and player.",
                    fontSize = 14.sp,
                )

                HorizontalDividerMMD(
                    thickness = 1.dp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )

                AboutValue(label = "App version", value = BuildConfig.VERSION_NAME)
                AboutValue(label = "Version code", value = BuildConfig.VERSION_CODE.toString())
                AboutValue(label = "Build type", value = BuildConfig.BUILD_TYPE)
                AboutValue(label = "Source revision", value = BuildConfig.GIT_COMMIT)
                AboutValue(label = "Built (UTC)", value = BuildConfig.BUILD_TIMESTAMP)
            }
        }
    }
}

@Composable
private fun AboutValue(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        TextMMD(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        TextMMD(
            text = value,
            fontSize = 15.sp,
        )
    }
    HorizontalDividerMMD(thickness = 1.dp)
}
