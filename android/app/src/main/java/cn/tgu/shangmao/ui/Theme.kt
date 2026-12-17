package cn.tgu.shangmao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** H5 设计变量（app.css :root） */
val TguBg = Color(0xFFF4F4F7)
val TguCard = Color(0xFFFFFFFF)
val TguCard2 = Color(0xFFF7F7FA)
val TguInk = Color(0xFF17171B)
val TguInk2 = Color(0xFF4A4A52)
val TguSub = Color(0xFF8A8A93)
val TguLine = Color(0x14000000)
val TguBlue = Color(0xFF2F6BDD)
val TguBlueSoft = Color(0xFFE9EFFB)
val TguRed = Color(0xFFD13438)
val TguPurple = Color(0xFF7A1F78)

val TguCardShape = RoundedCornerShape(20.dp)

/** 玻璃液态效果：1 = 纯白实心，0.55 = 最通透（由设置滑杆写入） */
var TguGlass by mutableStateOf(1f)

fun Modifier.tguCard(): Modifier = this
    .shadow(elevation = 10.dp, shape = TguCardShape, clip = false)
    .background(TguCard.copy(alpha = TguGlass), TguCardShape)

/** 大标题 + 副标题（H5 .page-title / .page-sub） */
@Composable
fun PageHeader(title: String, sub: String = "") {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp)) {
        Text(title, color = TguInk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
        if (sub.isNotEmpty()) {
            Text(sub, color = TguSub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** 卡片内的一行（H5 .row） */
@Composable
fun TguRow(icon: String, title: String, sub: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .background(TguCard2, RoundedCornerShape(9.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Text(icon, fontSize = 15.sp)
        }
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(title, color = TguInk, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotEmpty()) Text(sub, color = TguSub, fontSize = 11.5.sp)
        }
    }
}
