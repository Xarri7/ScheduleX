package com.example.schedulex

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun ReferenceWidgetPreview(d: WidgetDesign, model: WidgetPresentation, size: Int, now: LocalDateTime, bg: Color, fg: Color) {
    val wide = size != 0
    val tall = size == 2
    val accent = Color(d.accent)
    BoxWithConstraints(Modifier.width(if (wide) 320.dp else 160.dp).height(if (tall) 340.dp else 180.dp)
        .clip(RoundedCornerShape(d.radius.dp))
        .then(if (d.frosted) remember(bg, accent, d.opacity, d.radius, d.frost, d.sheen) {
            Modifier.drawWithCache {
                val glass = frostedWidgetBackground(bg, accent, d.opacity, this.size.width.toDp().value, this.size.height.toDp().value, d.radius, d.frost, d.sheen).asImageBitmap()
                onDrawBehind { drawImage(glass, dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt())) }
            }
        } else Modifier.background(bg.copy(alpha=d.opacity))
            .background(Brush.linearGradient(listOf(if (d.gradient) accent.copy(alpha=.15f*d.opacity) else Color.Transparent,Color.Transparent)))
            .border(1.dp,fg.copy(alpha=.1f),RoundedCornerShape(d.radius.dp)))
        .padding(14.dp)) {
        val panelWidth = (maxWidth + 28.dp) * .38f
        Row(Modifier.fillMaxSize(), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(model.label.uppercase(),modifier=Modifier.weight(1f),color=accent,fontSize=9.sp,lineHeight=11.sp,fontWeight=FontWeight.Bold,maxLines=1)
                    Box(Modifier.size(24.dp), contentAlignment=Alignment.Center) { Text("↻",color=accent,fontSize=18.sp,lineHeight=20.sp) }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(wide && d.mode!="Minimal") Box(Modifier.size(30.dp).background(accent.copy(alpha=.18f),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center) {
                        Text(subjectSymbol(model.focus?.lesson?.title ?: ""),color=fg,fontSize=17.sp,fontWeight=FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(model.focus?.lesson?.widgetTitle(d.group) ?: audienceLabel(d.group),color=fg,fontSize=d.fontSize.coerceAtMost(if(tall)24f else 16f).sp,lineHeight=18.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                        if(d.room && model.focus!=null) Text("каб. ${model.focus.lesson.room.ifBlank { "—" }}",color=fg,fontSize=10.sp,lineHeight=12.sp,maxLines=1)
                    }
                }
                if(d.teacher && tall && model.focus?.lesson?.teacher?.isNotBlank()==true) Text(model.focus.lesson.teacher,color=fg,fontSize=11.sp,lineHeight=14.sp,maxLines=2)
                Spacer(Modifier.weight(1f))
                val primaryIsTimer = model.countdownTarget != null && model.primaryValue == model.countdown.substringAfter(" · ")
                val primary = if(primaryIsTimer) liveCountdownText(model.countdownTarget!!,now) else model.primaryValue
                if (model.focus != null) Text(primary,color=fg,fontSize=if(primary.length>13)15.sp else if(wide)22.sp else 18.sp,lineHeight=26.sp,fontWeight=FontWeight.Bold,maxLines=1)
                if (model.primaryCaption.isNotBlank()) Text(model.primaryCaption,color=accent,fontSize=11.sp,lineHeight=14.sp,maxLines=1)
                val hint=if(model.countdownTarget!=null && !primaryIsTimer) model.countdown.substringBefore(" · ")+" · "+liveCountdownText(model.countdownTarget,now) else model.bellTime
                if(hint.isNotBlank()) Text(hint,color=fg,fontSize=10.sp,lineHeight=12.sp,maxLines=1)
                model.progress?.let { progress ->
                    Box(Modifier.fillMaxWidth().padding(top=5.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(fg.copy(alpha = .16f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(accent))
                    }
                }
                if(wide && tall && model.total>0) Text("Пар: ${model.completed}/${model.total} · ${model.dateLabel}",color=accent,fontSize=9.sp,lineHeight=12.sp,modifier=Modifier.padding(top=8.dp),maxLines=1)
            }
            if(wide && d.mode!="Minimal" && model.rows.isNotEmpty()) {
                Column(Modifier.width(panelWidth).fillMaxHeight().background(fg.copy(alpha=if(d.frosted).055f else .09f),RoundedCornerShape(18.dp))
                    .padding(10.dp).verticalScroll(rememberScrollState())) {
                    Text(if(d.mode=="Full Day") "ВЕСЬ ДЕНЬ" else if(d.mode=="Timeline") "ЛИНИЯ ДНЯ" else "ДАЛЕЕ",color=accent,fontSize=9.sp,lineHeight=11.sp,fontWeight=FontWeight.Bold,maxLines=1)
                    model.rows.take(if(tall) model.rows.size else 3).forEach {
                        Spacer(Modifier.height(if(d.dense)5.dp else 8.dp))
                        Text(it.lesson.widgetTitle(d.group),color=fg,fontSize=12.sp,lineHeight=14.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        val day=when(it.date) {now.toLocalDate()->"";now.toLocalDate().plusDays(1)->"Завтра ";else->it.date.format(DateTimeFormatter.ofPattern("dd.MM"))+" "}
                        Text(day+widgetClock(it.lesson.start,d.twelveHour)+if(d.room)" · ${it.lesson.room.ifBlank { "—" }}" else "",color=fg,fontSize=9.sp,lineHeight=11.sp,maxLines=1)
                    }
                }
            }
        }
    }
}
