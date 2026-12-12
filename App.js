import React,{useState,useEffect,useRef} from 'react';
import {View,Text,StyleSheet,ScrollView,Pressable,Switch,PermissionsAndroid,Platform,Linking,Alert,StatusBar,AppState} from 'react-native';
import {SafeAreaProvider,SafeAreaView} from 'react-native-safe-area-context';
import {requireOptionalNativeModule} from 'expo-modules-core';
const native=requireOptionalNativeModule('PapandaBuds');
const {summary,sinceDays}=require('./analytics.cjs');
const C={bg:'#151719',card:'#212427',fg:'#f2f2f0',muted:'#a6aaad',accent:'#f08b42',border:'#333638'};
const empty={distribution:[],days:[],places:[],devices:[],battery:[],lastBattery:[],lastPlace:[]};
const pct=v=>v==null?'—':`${Math.round(v)}%`;
const time=s=>`${Math.floor(s/3600)} ч ${Math.floor(s%3600/60)} мин`;
const date=t=>new Date(t).toLocaleString('ru-RU');
function Button({children,onPress,active=false,disabled=false}){return <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress} style={[s.button,active&&s.active,disabled&&{opacity:.45}]}><Text style={[s.buttonText,active&&{color:C.bg}]}>{children}</Text></Pressable>}
function Card({title,children}){return <View style={s.card}>{title&&<Text style={s.heading}>{title}</Text>}{children}</View>}
function Caption({children}){return <Text style={s.caption}>{children}</Text>}
function Metric({label,value}){return <View style={s.metric}><Caption>{label}</Caption><Text style={s.value}>{value}</Text></View>}
function Row({label,value}){return <View style={s.line}><Text style={[s.text,{flex:1}]}>{label}</Text><Text style={s.text}>{value}</Text></View>}
function Bar({label,value,fraction}){return <View style={{gap:5}}><Row label={label} value={value}/><View style={s.track}><View style={[s.fill,{width:`${Math.max(0,Math.min(1,fraction||0))*100}%`}]}/></View></View>}
async function permissions(location){if(Platform.Version>=31){const p=await PermissionsAndroid.request('android.permission.BLUETOOTH_CONNECT');if(p!==PermissionsAndroid.RESULTS.GRANTED)throw Error('Разрешите подключение Bluetooth.');}if(Platform.Version>=33)await PermissionsAndroid.request('android.permission.POST_NOTIFICATIONS');if(location){const r=await PermissionsAndroid.requestMultiple([PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION,PermissionsAndroid.PERMISSIONS.ACCESS_COARSE_LOCATION]);if(!Object.values(r).includes(PermissionsAndroid.RESULTS.GRANTED))throw Error('Геолокация не разрешена. Выключите её или предоставьте доступ.');}}
function Screen(){const [tab,setTab]=useState('Главная'),[days,setDays]=useState(7),[status,setStatus]=useState({}),[report,setReport]=useState(empty),[geo,setGeo]=useState(false),[threshold,setThreshold]=useState(80),[minutes,setMinutes]=useState(20),[error,setError]=useState(''),[busy,setBusy]=useState(false);
const initialized = useRef(false);
const [refreshRevision, setRefreshRevision] = useState(0);
useEffect(() => {
  let timer;
  let generation = 0;

  function sync(state) {
    clearTimeout(timer);
    const current = ++generation;
    if (state === 'active' || state == null) refresh(current);
  }

  async function refresh(current) {
    try {
      const next = JSON.parse(await native.status());
      if (current !== generation) return;
      setStatus(next);
      if (!initialized.current) {
        initialized.current = true;
        setThreshold(next.threshold);
        setMinutes(next.minutes);
        setGeo(next.location);
      }
      const result = JSON.parse(await native.report(sinceDays(days), next.device ?? null));
      if (current !== generation) return;
      setReport(result);
      setError('');
    } catch (error) {
      if (current === generation) setError(String(error.message || error));
    } finally {
      if (current === generation) timer = setTimeout(() => refresh(current), 5000);
    }
  }

  const subscription = AppState.addEventListener('change', sync);
  sync(AppState.currentState);
  return () => {
    generation++;
    clearTimeout(timer);
    subscription.remove();
  };
}, [days, refreshRevision]);
const action=async fn=>{if(busy)return;setBusy(true);try{await fn();setRefreshRevision(revision=>revision+1)}catch(e){setError(String(e.message||e));Alert.alert('Papanda Buds',String(e.message||e))}finally{setBusy(false)}};
const stats=summary(report.distribution);const level=status.max?100*status.volume/status.max:null;const device=status.device||'Нет единственного Bluetooth-аудиоустройства';const batteryLatest=status.device===report.lastBattery[0]?.device?report.lastBattery[0]:null;const lastPlace=report.lastPlace[0];
const openMap=p=>Alert.alert('Открыть внешнюю карту?','Координаты будут переданы приложению или сайту карты.',[{text:'Отмена'},{text:'Открыть',onPress:()=>Linking.openURL(`https://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=16/${p.lat}/${p.lon}`).catch(e=>setError(String(e)))}]);
return <SafeAreaView style={s.safe}><StatusBar barStyle="light-content" backgroundColor={C.bg}/><View style={s.header}><View><Text style={s.brand}>papanda <Text style={{color:C.accent}}>buds</Text></Text><Caption>Личный аудиодневник · 0.1</Caption></View><Text style={{color:status.running?C.accent:C.muted,fontSize:13}}>{status.running?'● Сбор':'○ Стоп'}</Text></View><ScrollView contentContainerStyle={s.content}>
{error!==''&&<Card title="Ошибка"><Caption>{error}</Caption></Card>}
{tab!=='Главная'&&tab!=='Настройки'&&<View style={s.controls}>{[1,7,30,90].map(d=><Button key={d} active={days===d} onPress={()=>setDays(d)}>{d===1?'Сегодня':`${d} дн.`}</Button>)}</View>}
{tab==='Главная'&&<><Card title="Аудиоустройство"><Text style={s.device}>{device}</Text><Caption>{status.active?'Вероятное Bluetooth-воспроизведение':'Активное Bluetooth-воспроизведение не обнаружено'}</Caption><View style={s.grid}><Metric label="Громкость" value={pct(level)}/><Metric label="Усиление Android" value={status.gain==null?'—':`${status.gain.toFixed(1)} дБ`}/><Metric label="Общий заряд*" value={batteryLatest?pct(batteryLatest.level):'—'}/><Metric label="Записано за период" value={time(stats.seconds)}/></View><View style={s.controls}><Button disabled={!status.max||busy} onPress={()=>action(()=>native.setVolume(status.volume-1))}>− Громкость</Button><Button disabled={!status.max||busy} onPress={()=>action(()=>native.setVolume(status.volume+1))}>+ Громкость</Button></View><Caption>* Только если Android сообщил заряд. Не левый, правый или кейс.</Caption></Card><Card title="Фоновый сбор"><View style={s.line}><Text style={s.text}>Записывать места прослушивания</Text><Switch value={geo} disabled={!!status.running||busy} onValueChange={setGeo} trackColor={{true:C.accent}}/></View><Button active disabled={busy} onPress={()=>action(async()=>{if(status.running)await native.stop();else{await permissions(geo);await native.settings(threshold,minutes);await native.start(geo)}})}>{status.running?'Остановить сбор':'Начать сбор'}</Button><Caption>Запускается вручную. Работает через постоянное уведомление; после перезагрузки потребуется новый запуск.</Caption></Card><Card title="Последнее место">{lastPlace?<><Row label="Записано" value={date(lastPlace.ts)}/><Button onPress={()=>openMap(lastPlace)}>Открыть на карте</Button></>:<Caption>Нет координат. Включите геолокацию до начала сбора.</Caption>}</Card></>}
{tab==='Статистика'&&<><Card title="Прослушивание"><View style={s.grid}><Metric label="Время" value={time(stats.seconds)}/><Metric label="Средняя" value={pct(stats.mean)}/><Metric label="Медиана" value={pct(stats.median)}/><Metric label="P90 / P95" value={`${pct(stats.p90)} / ${pct(stats.p95)}`}/><Metric label="Максимум" value={pct(stats.max)}/><Metric label="≥ 80%" value={time(stats.bins[3])}/></View></Card><Card title="Распределение громкости">{['0–39%','40–59%','60–79%','80–100%'].map((n,i)=><Bar key={n} label={n} value={time(stats.bins[i])} fraction={stats.bins[i]/stats.seconds}/>)}</Card><Card title="По дням">{report.days.length?report.days.slice().reverse().map(d=><Bar key={d.day} label={`${d.day} · ${pct(d.mean)}`} value={time(d.seconds)} fraction={d.seconds/Math.max(...report.days.map(x=>x.seconds))}/>):<Caption>Пока нет наблюдений.</Caption>}</Card><Card title="По устройствам">{report.devices.map(d=><Row key={d.device} label={d.device} value={`${time(d.seconds)} · ${pct(d.mean)}`}/>)}<Caption>Устройства определяются по имени; одинаковые имена могут объединяться.</Caption></Card></>}
{tab==='Зарядка'&&<><Card title="История общего заряда"><Caption>Доступность зависит от прошивки и Bluetooth-событий Android. Повышение уровня — наблюдение, а не подтверждённый цикл зарядки.</Caption>{report.battery.length?report.battery.slice(0,100).map((b,i)=><Row key={i} label={`${b.device} · ${date(b.ts)}`} value={pct(b.level)}/>):<Caption>Нет зарегистрированных событий заряда.</Caption>}</Card><Card title="Galaxy Buds2 Pro"><Row label="Левый" value="Нет данных"/><Row label="Правый" value="Нет данных"/><Row label="Кейс" value="Нет данных"/><Caption>Прямой протокол Samsung, ANC и прогноз деградации ещё не реализованы. Wearable не отключается.</Caption></Card></>}
{tab==='Места'&&<><Card title="Где вы слушали"><Caption>Группировка координат по сетке 0,001°. Показано до 100 наиболее посещаемых ячеек. Карты открываются только по вашей команде.</Caption>{report.places.length?report.places.map((p,i)=><View key={i} style={{gap:7,borderBottomWidth:1,borderColor:C.border,paddingBottom:10}}><Row label={`${p.lat.toFixed(3)}, ${p.lon.toFixed(3)}`} value={time(p.seconds)}/><Row label="Средняя громкость" value={pct(p.mean)}/><Button onPress={()=>openMap(p)}>На карте</Button></View>):<Caption>Нет записанных мест.</Caption>}</Card></>}
{tab==='Настройки'&&<><Card title="Предупреждение о громкости"><Caption>Порог системной громкости, не безопасный акустический предел.</Caption><Row label="Порог" value={`${threshold}%`}/><View style={s.controls}>{[60,70,80,90,100].map(n=><Button key={n} active={threshold===n} onPress={()=>{setThreshold(n);action(()=>native.settings(n,minutes))}}>{n}%</Button>)}</View><Row label="Длительность" value={`${minutes} мин`}/><View style={s.controls}>{[5,10,20,30,60].map(n=><Button key={n} active={minutes===n} onPress={()=>{setMinutes(n);action(()=>native.settings(threshold,n))}}>{n}</Button>)}</View></Card><Card title="Данные и конфиденциальность"><Caption>SQLite на телефоне. Нет микрофона, аналитики, облачной передачи. Экспорт включает точные координаты, если вы разрешили сбор.</Caption><Button onPress={()=>action(()=>native.export())}>Экспорт полного JSON</Button></Card><Card title="Диагностика"><Row label="Служба" value={status.running?'Активна':'Остановлена'}/><Caption>{status.lastError||'Нет зарегистрированных ошибок службы'}</Caption><Caption>Громкость и маршрут оценочные. Относительные дБ не являются дБ SPL. Никакая калибровка пока не применяется.</Caption><Button onPress={()=>Linking.openSettings()}>Настройки Android</Button></Card></>}
</ScrollView><View style={s.nav}>{['Главная','Статистика','Зарядка','Места','Настройки'].map(n=><Pressable key={n} accessibilityRole="tab" accessibilityState={{selected:n===tab}} onPress={()=>setTab(n)} style={s.navItem}><Text style={{color:n===tab?C.accent:C.muted,fontSize:11,fontWeight:n===tab?'700':'400'}}>{n}</Text></Pressable>)}</View></SafeAreaView>}
export default function App() {
  return <SafeAreaProvider>{native ? <Screen/> : (
    <SafeAreaView style={s.safe}>
      <StatusBar barStyle="light-content" backgroundColor={C.bg}/>
      <View style={s.content}>
        <Card title="Не удалось запустить Papanda Buds">
          <Caption>Модуль мониторинга отсутствует. Установите APK Papanda Buds, собранный с нативным модулем. Expo Go не поддерживает мониторинг.</Caption>
        </Card>
      </View>
    </SafeAreaView>
  )}</SafeAreaProvider>;
}
const s=StyleSheet.create({safe:{flex:1,backgroundColor:C.bg},header:{paddingHorizontal:16,paddingVertical:12,flexDirection:'row',alignItems:'center',justifyContent:'space-between'},brand:{fontSize:27,fontWeight:'800',color:C.fg},content:{padding:14,gap:12,paddingBottom:24},card:{backgroundColor:C.card,borderRadius:18,padding:15,gap:12},heading:{color:C.fg,fontSize:17,fontWeight:'700'},caption:{color:C.muted,fontSize:13,lineHeight:19},device:{color:C.fg,fontSize:20,fontWeight:'600'},grid:{flexDirection:'row',flexWrap:'wrap',rowGap:12},metric:{width:'50%',gap:4},value:{color:C.fg,fontSize:23,fontWeight:'700'},line:{flexDirection:'row',justifyContent:'space-between',alignItems:'center',gap:8},text:{color:C.fg,fontSize:14,flexShrink:1},controls:{flexDirection:'row',flexWrap:'wrap',gap:6},button:{backgroundColor:'#303438',borderRadius:12,paddingVertical:12,paddingHorizontal:11,alignItems:'center',justifyContent:'center',minHeight:44},active:{backgroundColor:C.accent},buttonText:{color:C.fg,fontWeight:'600',fontSize:13},track:{backgroundColor:'#333638',height:9,borderRadius:5,overflow:'hidden'},fill:{height:9,backgroundColor:C.accent,borderRadius:5},nav:{flexDirection:'row',borderTopWidth:1,borderColor:C.border,backgroundColor:C.card},navItem:{flex:1,alignItems:'center',paddingVertical:16}});
