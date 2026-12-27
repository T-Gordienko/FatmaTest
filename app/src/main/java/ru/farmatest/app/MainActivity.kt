package ru.farmatest.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

data class Q(val id:String, val section:String, val question:String, val options:List<String>, val correct:Set<Int>, val hasKey:Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = assets.open("questions.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(raw).getJSONArray("questions")
        val bank = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i); val opts = o.getJSONArray("options")
            val c = o.getJSONArray("correct")
            Q(o.getString("id"), o.getString("section"), o.getString("question"),
                (0 until opts.length()).map { opts.getString(it) },
                (0 until c.length()).map { c.getInt(it) }.toSet(), o.optBoolean("hasKey"))
        }
        setContent { FarmaApp(bank) }
    }
}

private val Bg = Color(0xFF10151D)
private val Panel = Color(0xFF1B2430)
private val Accent = Color(0xFF70D6B2)
private val Muted = Color(0xFF9EACBC)

@Composable fun FarmaApp(bank: List<Q>) {
    var selectedSection by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var active by remember { mutableStateOf<List<Q>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var picks by remember { mutableStateOf(setOf<Int>()) }
    var checked by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var showResult by remember { mutableStateOf(false) }
    val sections = bank.map { it.section }.distinct()
    MaterialTheme(colorScheme = darkColorScheme(primary=Accent, background=Bg, surface=Panel)) {
        Surface(Modifier.fillMaxSize(), color=Bg) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                if (active.isNotEmpty()) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={ active= emptyList(); showResult=false }) { Icon(Icons.Default.ArrowBack, null, tint=Color.White) }
                        Text("Тестирование", color=Color.White, fontSize=20.sp, fontWeight=FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${index+1}/${active.size}", color=Muted)
                    }
                    if (showResult) {
                        Spacer(Modifier.height(32.dp))
                        Text("Результат", color=Color.White, fontSize=28.sp, fontWeight=FontWeight.Bold)
                        Text("Правильных ответов: $score из $answered", color=Accent, fontSize=20.sp)
                        Spacer(Modifier.height(20.dp))
                        Button(onClick={ active=emptyList(); showResult=false }, colors=ButtonDefaults.buttonColors(containerColor=Accent)) { Text("На главную", color=Bg) }
                    } else {
                        LinearProgressIndicator(progress={ (index+1).toFloat()/active.size }, modifier=Modifier.fillMaxWidth(), color=Accent)
                        Spacer(Modifier.height(18.dp))
                        val q = active[index]
                        Text(q.section, color=Accent, fontSize=12.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(q.question, color=Color.White, fontSize=21.sp, fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.height(18.dp))
                        q.options.forEachIndexed { n, option ->
                            val chosen = n in picks
                            val reveal = checked && q.hasKey
                            val isCorrect = n in q.correct
                            val tint = when { reveal && isCorrect -> Color(0xFF245A49); chosen -> Color(0xFF34445A); else -> Panel }
                            Row(Modifier.fillMaxWidth().padding(vertical=4.dp).background(tint, RoundedCornerShape(12.dp))
                                .clickable(enabled=!checked) { picks = if (chosen) picks-n else picks+n }.padding(14.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(checked=chosen, onCheckedChange={ v -> picks=if(v) picks+n else picks-n }, enabled=!checked,
                                    colors=CheckboxDefaults.colors(checkedColor=Accent))
                                Text(option, color=Color.White, modifier=Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (checked) {
                            Text(if(q.hasKey) { if(picks==q.correct) "Верно!" else "Есть ошибка. Правильный ответ выделен." }
                                 else "В исходном файле для этого вопроса нет отметки правильного ответа — оценка не выставляется.",
                                color=if(q.hasKey) Accent else Muted)
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            if (!checked) Button(onClick={
                                if(picks.isNotEmpty()) { checked=true; if(q.hasKey) { answered++; if(picks==q.correct) score++ } }
                            }, modifier=Modifier.weight(1f), colors=ButtonDefaults.buttonColors(containerColor=Accent)) {
                                Text("Проверить", color=Bg)
                            } else Button(onClick={
                                if(index+1<active.size) { index++; picks= emptySet(); checked=false }
                                else showResult=true
                            }, modifier=Modifier.weight(1f), colors=ButtonDefaults.buttonColors(containerColor=Accent)) {
                                Text(if(index+1<active.size) "Далее" else "Итоги", color=Bg)
                            }
                        }
                    }
                } else {
                    Text("ФармаТест", color=Color.White, fontSize=30.sp, fontWeight=FontWeight.Bold)
                    Text("Тренажёр по фармакологии", color=Muted, fontSize=14.sp)
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(value=query, onValueChange={query=it}, modifier=Modifier.fillMaxWidth(),
                        placeholder={Text("Поиск по вопросам и темам")}, leadingIcon={Icon(Icons.Default.Search,null)},
                        singleLine=true, colors=OutlinedTextFieldDefaults.colors(unfocusedTextColor=Color.White, focusedTextColor=Color.White))
                    Spacer(Modifier.height(14.dp))
                    Card(colors=CardDefaults.cardColors(containerColor=Panel), modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("${bank.size} вопросов в базе", color=Color.White, fontWeight=FontWeight.Bold)
                            Text("Тренировка • выбор нескольких ответов • работа офлайн", color=Muted, fontSize=12.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Разделы", color=Color.White, fontSize=18.sp, fontWeight=FontWeight.Bold)
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(sections.filter { it.contains(query,true) || bank.any { q -> q.section==it && q.question.contains(query,true) } }) { section ->
                            val count=bank.count { it.section==section }
                            Card(Modifier.fillMaxWidth().clickable {
                                active=bank.filter { it.section==section && (query.isBlank() || it.question.contains(query,true) || it.options.any { a->a.contains(query,true) }) }
                                index=0; picks= emptySet(); checked=false; score=0; answered=0; showResult=false
                            }, colors=CardDefaults.cardColors(containerColor=Panel)) {
                                Row(Modifier.padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(section, color=Color.White, fontWeight=FontWeight.SemiBold)
                                        Text("$count вопросов", color=Muted, fontSize=12.sp)
                                    }
                                    Text("›", color=Accent, fontSize=26.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick={ active=bank.filter { query.isBlank() || it.question.contains(query,true) || it.options.any { a->a.contains(query,true) } }.shuffled(); index=0; picks= emptySet(); checked=false; score=0; answered=0; showResult=false },
                        modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=Accent)) { Text("Случайные вопросы", color=Bg) }
                }
            }
        }
    }
}
