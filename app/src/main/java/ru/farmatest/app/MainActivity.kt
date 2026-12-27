package ru.farmatest.app

import android.os.Bundle
import android.content.Context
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
import org.json.JSONArray
import org.json.JSONObject

data class Q(val id:String, val section:String, val number:Int, val question:String, val options:List<String>, val correct:Set<Int>, val hasKey:Boolean)

private fun parseBank(raw:String, sourceNumbers:Map<String,Int> = emptyMap()): List<Q> {
    val arr=JSONObject(raw).getJSONArray("questions")
    return (0 until arr.length()).map { i ->
        val o=arr.getJSONObject(i); val opts=o.getJSONArray("options"); val c=o.optJSONArray("correct") ?: JSONArray()
        Q(o.optString("id","q"+i),o.optString("section","Без раздела"),o.optInt("number",sourceNumbers[o.optString("id")] ?: i+1),o.optString("question"),
            (0 until opts.length()).map { opts.getString(it) },
            (0 until c.length()).map { c.getInt(it) }.toSet(),o.optBoolean("hasKey",false))
    }
}
private fun encodeBank(bank:List<Q>):String {
    val root=JSONObject(); root.put("appName","ФармаТест")
    val arr=JSONArray()
    bank.forEach { q ->
        val o=JSONObject(); o.put("id",q.id); o.put("section",q.section); o.put("number",q.number); o.put("question",q.question)
        o.put("options",JSONArray(q.options)); o.put("correct",JSONArray(q.correct.sorted()))
        o.put("hasKey",q.hasKey); arr.put(o)
    }
    root.put("questions",arr); return root.toString()
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs=getSharedPreferences("farmatest",Context.MODE_PRIVATE)
        val sourceRaw=assets.open("questions.json").bufferedReader().use { it.readText() }
        val sourceBank=parseBank(sourceRaw)
        val sourceNumbers=sourceBank.associate { it.id to it.number }
        val saved=prefs.getString("bank",null)
        val initial=if(saved!=null) runCatching { parseBank(saved,sourceNumbers) }.getOrNull() else null
        val bank=initial ?: sourceBank
        val savedSections=prefs.getStringSet("sections",null)?.toList() ?: bank.map{it.section}.distinct()
        val completed=prefs.getStringSet("completedQuestions", emptySet())?.toSet() ?: emptySet()
        setContent { FarmaApp(bank,savedSections,completed,
            { updated -> prefs.edit().putString("bank",encodeBank(updated)).apply() },
            { names -> prefs.edit().putStringSet("sections",names.toSet()).apply() },
            { ids -> prefs.edit().putStringSet("completedQuestions",ids).apply() }) }
    }
}

private val Bg=Color(0xFF10151D)
private val Panel=Color(0xFF1B2430)
private val Accent=Color(0xFF70D6B2)
private val Muted=Color(0xFF9EACBC)

@Composable
fun FarmaApp(initial:List<Q>, initialSections:List<String>, initialCompleted:Set<String>,
    save:(List<Q>)->Unit, saveSections:(List<String>)->Unit, saveCompleted:(Set<String>)->Unit) {
    var bank by remember { mutableStateOf(initial) }
    var sections by remember { mutableStateOf(initialSections) }
    var completed by remember { mutableStateOf(initialCompleted) }
    var selectedSection by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var active by remember { mutableStateOf<List<Q>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var picks by remember { mutableStateOf(setOf<Int>()) }
    var checked by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var showResult by remember { mutableStateOf(false) }
    var editQuestion by remember { mutableStateOf<Q?>(null) }
    var addQuestion by remember { mutableStateOf(false) }
    var sectionDialog by remember { mutableStateOf(false) }
    var sectionName by remember { mutableStateOf("") }
    var renameOld by remember { mutableStateOf<String?>(null) }
    var deleteSection by remember { mutableStateOf<String?>(null) }
    fun commit(next:List<Q>) { bank=next; save(next) }
    fun commitSections(next:List<String>) { sections=next; saveSections(next) }
    fun start(list:List<Q>) { active=list; index=0; picks=emptySet(); checked=false; score=0; answered=0; showResult=false }

    val appShapes=Shapes(extraSmall=RoundedCornerShape(10.dp),small=RoundedCornerShape(14.dp),medium=RoundedCornerShape(20.dp),large=RoundedCornerShape(26.dp),extraLarge=RoundedCornerShape(30.dp))
    MaterialTheme(colorScheme=darkColorScheme(primary=Accent,background=Bg,surface=Panel),shapes=appShapes) {
        Surface(Modifier.fillMaxSize(),color=Bg) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=16.dp, vertical=12.dp)) {
                if(active.isNotEmpty()) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={active=emptyList();showResult=false}) { Icon(Icons.Default.ArrowBack,null,tint=Color.White) }
                        Text("Тестирование",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.weight(1f)); Text("${index+1}/${active.size}",color=Muted)
                    }
                    if(showResult) {
                        Spacer(Modifier.height(30.dp)); Text("Результат",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)
                        Text("Правильных ответов: $score из $answered",color=Accent,fontSize=20.sp)
                        Button(onClick={active=emptyList()},colors=ButtonDefaults.buttonColors(containerColor=Accent)) { Text("На главную",color=Bg) }
                    } else {
                        LinearProgressIndicator(progress={ (index+1).toFloat()/active.size },modifier=Modifier.fillMaxWidth().height(7.dp),color=Accent,trackColor=Panel)
                        Spacer(Modifier.height(18.dp))
                        val q=active[index]
                        Text(q.section,color=Accent,fontSize=12.sp); Spacer(Modifier.height(8.dp))
                        Text("Вопрос ${q.number}",color=Accent,fontSize=13.sp,fontWeight=FontWeight.Bold); Spacer(Modifier.height(5.dp))
                        Text(q.question,color=Color.White,fontSize=21.sp,fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.height(18.dp))
                        q.options.forEachIndexed { n,option ->
                            val chosen=n in picks; val reveal=checked && q.hasKey
                            val tint=if(reveal && n in q.correct) Color(0xFF245A49) else if(chosen) Color(0xFF34445A) else Panel
                            Row(Modifier.fillMaxWidth().padding(vertical=4.dp).background(tint,RoundedCornerShape(12.dp))
                                .clickable(enabled=!checked) { picks=if(chosen) picks-n else picks+n }.padding(12.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(checked=chosen,onCheckedChange={v->picks=if(v)picks+n else picks-n},enabled=!checked)
                                Text(option,color=Color.White,modifier=Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if(checked) Text(if(q.hasKey) { if(picks==q.correct) "Верно!" else "Есть ошибка. Правильный ответ выделен." }
                            else "Правильный ответ пока не отмечен.",color=Accent)
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            if(!checked) Button(onClick={if(picks.isNotEmpty()){checked=true;completed=completed+q.id;saveCompleted(completed);if(q.hasKey){answered++;if(picks==q.correct)score++}}},modifier=Modifier.weight(1f),shape=RoundedCornerShape(16.dp)) { Text("Проверить") }
                            else Button(onClick={if(index+1<active.size){index++;picks=emptySet();checked=false}else showResult=true},modifier=Modifier.weight(1f)) { Text(if(index+1<active.size)"Далее" else "Итоги") }
                        }
                    }
                } else if(selectedSection!=null) {
                    val section=selectedSection!!
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={selectedSection=null}) { Icon(Icons.Default.ArrowBack,null,tint=Color.White) }
                        Text(section,color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold)
                    }
                    val topicQuestions=bank.filter{it.section==section}
                    val topicDone=topicQuestions.count{it.id in completed}
                    val topicPercent=if(topicQuestions.isEmpty()) 0 else topicDone*100/topicQuestions.size
                    Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("Прогресс темы",color=Color.White,fontWeight=FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text("$topicPercent%",color=Accent,fontWeight=FontWeight.Bold,fontSize=20.sp)
                            }
                            LinearProgressIndicator(progress={topicDone.toFloat()/topicQuestions.size.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(8.dp),color=Accent,trackColor=Bg)
                            Text("$topicDone из ${topicQuestions.size} вопросов пройдено",color=Muted,fontSize=12.sp)
                        }
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button(onClick={start(bank.filter{it.section==section}.sortedBy{it.number})},modifier=Modifier.weight(1f)) { Text("Начать тест") }
                        OutlinedButton(onClick={addQuestion=true}) { Text("Добавить") }
                        OutlinedButton(onClick={deleteSection=section}) { Text("Удалить раздел") }
                        OutlinedButton(onClick={renameOld=section;sectionName=section}) { Text("Переименовать") }
                    }
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(bank.filter{it.section==section},key={it.id}) { q ->
                            Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("№ ${q.number}  •  ${q.question}",color=Color.White,fontWeight=FontWeight.SemiBold)
                                    Text("${q.options.size} вариантов • "+if(q.hasKey)"ответ отмечен" else "ответ не отмечен",color=Muted,fontSize=12.sp)
                                    Row {
                                        TextButton(onClick={editQuestion=q}) { Text("Изменить") }
                                        TextButton(onClick={commit(bank.filterNot{it.id==q.id})}) { Text("Удалить",color=Color(0xFFFF8A8A)) }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(26.dp),modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text("ФАРМАТЕСТ",color=Accent,fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp)
                            Text("Учись уверенно.\nПроверяй знания.",color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Bold,lineHeight=32.sp)
                            Text("Тренажёр по фармакологии",color=Muted,fontSize=14.sp)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("${bank.size} вопросов",color=Color.White,fontWeight=FontWeight.SemiBold)
                                Spacer(Modifier.width(12.dp))
                                Text("${sections.size} тем",color=Muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),
                        placeholder={Text("Поиск по вопросам и темам")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true)
                    Spacer(Modifier.height(10.dp))
                    Text("${bank.size} вопросов в базе",color=Accent,fontWeight=FontWeight.Bold)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button(onClick={sectionDialog=true}) { Text("Новый раздел") }
                        OutlinedButton(onClick={start(bank.filter{query.isBlank()||it.question.contains(query,true)||it.options.any{a->a.contains(query,true)}}.shuffled())}) { Text("Случайные") }
                    }
                    Text("Разделы",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(sections.filter{it.contains(query,true)||bank.any{q->q.section==it&&q.question.contains(query,true)}},key={it}) { section ->
                            Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().clickable { selectedSection=section }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(section,color=Color.White,fontWeight=FontWeight.SemiBold)
                                        val topicQuestions=bank.filter{it.section==section}
                                        val done=topicQuestions.count{it.id in completed}
                                        val percent=if(topicQuestions.isEmpty()) 0 else done*100/topicQuestions.size
                                        Text("${topicQuestions.size} вопросов • пройдено $done",color=Muted,fontSize=12.sp)
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(progress={done.toFloat()/topicQuestions.size.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(6.dp),color=Accent,trackColor=Bg)
                                    }
                                    Text("$percent%",color=Accent,fontWeight=FontWeight.Bold,fontSize=16.sp)
                                    Text("›",color=Muted,fontSize=24.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if(sectionDialog) AlertDialog(onDismissRequest={sectionDialog=false},title={Text("Новый раздел")},
        text={OutlinedTextField(value=sectionName,onValueChange={sectionName=it},label={Text("Название раздела")})},
        confirmButton={TextButton(onClick={if(sectionName.isNotBlank()){commitSections((sections+sectionName.trim()).distinct());selectedSection=sectionName.trim();sectionDialog=false}}){Text("Создать")}},
        dismissButton={TextButton(onClick={sectionDialog=false}){Text("Отмена")}})
    if(renameOld!=null) AlertDialog(onDismissRequest={renameOld=null},title={Text("Переименовать раздел")},
        text={OutlinedTextField(value=sectionName,onValueChange={sectionName=it},label={Text("Название")})},
        confirmButton={TextButton(onClick={val old=renameOld!!;val name=sectionName.trim();if(name.isNotBlank()){commit(bank.map{if(it.section==old)it.copy(section=name)else it});commitSections(sections.map{if(it==old)name else it}.distinct());selectedSection=name};renameOld=null}){Text("Сохранить")}},
        dismissButton={TextButton(onClick={renameOld=null}){Text("Отмена")}})
    if(deleteSection!=null) AlertDialog(onDismissRequest={deleteSection=null},title={Text("Удалить раздел?")},
        text={Text("Все вопросы раздела тоже будут удалены.")},
        confirmButton={TextButton(onClick={val name=deleteSection!!;commit(bank.filterNot{it.section==name});commitSections(sections.filterNot{it==name});selectedSection=null;deleteSection=null}){Text("Удалить")}},
        dismissButton={TextButton(onClick={deleteSection=null}){Text("Отмена")}})
    if(addQuestion || editQuestion!=null) {
        QuestionEditor(section=selectedSection ?: "",nextNumber=(bank.filter{it.section==(selectedSection ?: "")}.maxOfOrNull{it.number} ?: 0)+1,existing=editQuestion,onClose={addQuestion=false;editQuestion=null},
            onSave={q ->
                val next=if(editQuestion==null) bank+q else bank.map{if(it.id==q.id)q else it}
                commit(next);addQuestion=false;editQuestion=null
            })
    }
}

@Composable
private fun QuestionEditor(section:String,nextNumber:Int,existing:Q?,onClose:()->Unit,onSave:(Q)->Unit) {
    var question by remember(existing) { mutableStateOf(existing?.question ?: "") }
    var options by remember(existing) { mutableStateOf(existing?.options ?: listOf("","","","")) }
    var correct by remember(existing) { mutableStateOf(existing?.correct ?: emptySet()) }
    var sectionName by remember(existing,section) { mutableStateOf(existing?.section ?: section) }
    AlertDialog(onDismissRequest=onClose,title={Text(if(existing==null)"Новый вопрос" else "Редактировать вопрос")},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=520.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(value=sectionName,onValueChange={sectionName=it},label={Text("Раздел")},singleLine=true)
                OutlinedTextField(value=question,onValueChange={question=it},label={Text("Текст вопроса")},modifier=Modifier.fillMaxWidth())
                Text("Варианты ответов. Отметь правильные:",fontSize=13.sp)
                options.forEachIndexed { i,opt ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=i in correct,onCheckedChange={v->correct=if(v)correct+i else correct-i})
                        OutlinedTextField(value=opt,onValueChange={v->options=options.toMutableList().also{it[i]=v}},label={Text("Вариант ${i+1}")},modifier=Modifier.weight(1f),singleLine=true)
                        if(options.size>2) TextButton(onClick={options=options.toMutableList().also{it.removeAt(i)};correct=correct.filter{it!=i}.map{if(it>i)it-1 else it}.toSet()}) { Text("×") }
                    }
                }
                TextButton(onClick={options=options+""}) { Text("+ Добавить вариант") }
            }
        },
        confirmButton={TextButton(onClick={
            val clean=options.map{it.trim()}
            if(question.isNotBlank()&&sectionName.isNotBlank()&&clean.count{it.isNotBlank()}>=2) {
                val filtered=clean.withIndex().filter{it.value.isNotBlank()}
                val remap=filtered.mapIndexedNotNull{new,pair->if(pair.index in correct)new else null}.toSet()
                onSave(Q(existing?.id ?: "user_"+System.currentTimeMillis(),sectionName.trim(),existing?.number ?: nextNumber,question.trim(),filtered.map{it.value},remap,remap.isNotEmpty()))
            }
        }) { Text("Сохранить") }},
        dismissButton={TextButton(onClick=onClose){Text("Отмена")}})
}
