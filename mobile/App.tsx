import {PermissionWelcome} from './src/PermissionWelcome';
import {usePhonePush,PhonePushSettings,disablePhonePush} from './src/push';
import {useFonts} from 'expo-font';
import {Text,TextInput} from './src/Typography';
import {CommunityContext,useCommunityState} from './src/community';
import { Wallet } from './src/wallet';
import { GroupOffers } from './src/group';
import { Chat } from './src/chat';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, BackHandler, Image, Keyboard, KeyboardAvoidingView, Pressable, ScrollView, StatusBar, StyleSheet, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { SafeAreaProvider, SafeAreaView,useSafeAreaInsets } from 'react-native-safe-area-context';
import { logout, onSessionInvalidated, restore, type User } from './src/api';
import { Profile, SignIn, VehicleForm, Vehicles } from './src/account';
import { BookingDetails, Bookings, Notifications } from './src/bookings';
import { demoMode } from './src/demo';
import type { Screen } from './src/navigation';
import { PinsForm, RideDetails, RideForm, Rides } from './src/rides';
import { Button, Card, colors, Copy, ErrorText, FieldFocus, styles, useAction } from './src/ui';

const titles: Record<Screen['kind'], string> = {
  chat: 'Ride community',
  group: 'Open Ride Group', wallet: 'Wallet', home: 'Share the journey.', search: 'Find a ride', rides: 'My rides', bookings: 'My bookings',
  notifications: 'Notifications', profile: 'Your profile', vehicles: 'My vehicles',
  settings: 'Account', login: 'Welcome back', register: 'Join FlexiRides', ride: 'Ride details', booking: 'Booking details',
  manifest: 'Passenger bookings', pins: 'Route pins', rideForm: 'Ride offer', vehicleForm: 'Vehicle details',
};
const publicScreens = new Set<Screen['kind']>(['home', 'search', 'ride', 'login', 'register']);
const home: Screen = { kind: 'home' };
const footer = [
  { kind: 'home', label: 'Home', icon: 'home-outline' },
  { kind: 'bookings', label: 'My Bookings', icon: 'ticket-outline' },
  { kind: 'rides', label: 'Offers', icon: 'car-outline' },
  { kind: 'chat', label: 'Chat', icon: 'chatbubbles-outline' },
  { kind: 'settings', label: 'Account', icon: 'person-outline' },
] as const;

function NativeApp() {
  const insets=useSafeAreaInsets();
  const [stack, setStack] = useState<Screen[]>([home]);
  const [user, setUser] = useState<User | null>(null);
  const [restoring, setRestoring] = useState(!demoMode);
  const [restoreError, setRestoreError] = useState('');
  const [keyboardVisible, setKeyboardVisible] = useState(false);
  const scroll = useRef<ScrollView>(null);
  const scrollOffset = useRef(0);
  function revealField() {
    const input = TextInput.State.currentlyFocusedInput();
    const viewport = scroll.current?.getNativeScrollRef();
    if (!input || !viewport) return;
    viewport.measureInWindow((_, top, __, height) => {
      input.measureInWindow((_, inputTop, __, inputHeight) => {
        if (viewport !== scroll.current?.getNativeScrollRef() || input !== TextInput.State.currentlyFocusedInput()) return;
        const bottom = Math.min(top + height, Keyboard.metrics()?.screenY ?? Infinity);
        const below = inputTop + inputHeight + 12 - bottom;
        const above = inputTop - top - 12;
        if (below > 0 || above < 0) {
          scroll.current?.scrollTo({ y: Math.max(0, scrollOffset.current + (below > 0 ? below : above)), animated: true });
        }
      });
    });
  }
  useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', () => {
      setKeyboardVisible(true);
      requestAnimationFrame(revealField);
    });
    const hide = Keyboard.addListener('keyboardDidHide', () => setKeyboardVisible(false));
    return () => { show.remove(); hide.remove(); };
  }, []);
  const action = useAction();
  const screen = stack[stack.length - 1];
  const [searchResults,setSearchResults]=useState(false);
  const [chatGroup,setChatGroup]=useState<number|undefined>();
  const canOffer=!!user&&user.travelPreference!=='PASSENGER';
  const canBook=!user||user.travelPreference!=='DRIVER';
  const community=useCommunityState(user?.id,screen.kind==='chat'?chatGroup:undefined);
  const go = (next: Screen) => {
    if(next.kind==='chat')setChatGroup(next.groupId);
    Keyboard.dismiss();
    setStack(previous => {
      const current = previous[previous.length - 1].kind;
      if (current === next.kind && !('id' in next)) return previous;
      if (['login', 'register'].includes(current) && ['login', 'register'].includes(next.kind))
        return [...previous.slice(0, -1), next];
      return [...previous, next];
    });
  };
  const phonePush=usePhonePush(user?.id,go,community.unread);
  const back = () => {if(screen.kind==='chat'&&chatGroup){setChatGroup(undefined);return;}setStack(previous => previous.length > 1 ? previous.slice(0, -1) : previous);};
  function signedIn(next: User) {
    setUser(next);
    setRestoreError('');
    setStack(previous => {
      const destination = previous[previous.length - 1];
      if (!publicScreens.has(destination.kind)) return previous;
      const parent = previous[previous.length - 2];
      return parent && !['home', 'login', 'register'].includes(parent.kind)
        ? previous.slice(0, -1) : [home];
    });
  }
  async function retrySession() {
    setRestoring(true);
    setRestoreError('');
    try { setUser(await restore()); }
    catch (error) { setRestoreError(error instanceof Error ? error.message : 'Unable to restore session.'); }
    finally { setRestoring(false); }
  }
  useEffect(() => {
    if (demoMode) return;
    let active = true;
    onSessionInvalidated(() => { if (active) { setUser(null); setStack([home, { kind: 'login' }]); } });
    restore().then(value => { if (active) setUser(value); })
      .catch(error => { if (active) setRestoreError(error instanceof Error ? error.message : 'Unable to restore session.'); })
      .finally(() => { if (active) setRestoring(false); });
    return () => { active = false; onSessionInvalidated(() => {}); };
  }, []);
  useEffect(() => {
    const listener = BackHandler.addEventListener('hardwareBackPress', () => {
      if (stack.length <= 1) return false;
      back();
      return true;
    });
    return () => listener.remove();
  }, [stack.length,screen.kind,chatGroup]);

  function content() {
    if (restoring && screen.kind !== 'home' && screen.kind !== 'search') return <Copy>Restoring your session…</Copy>;
    if (!user && !publicScreens.has(screen.kind)) return <SignIn create={false} onUser={signedIn} go={go} />;
    switch (screen.kind) {
      case 'chat': return user && <Chat userId={user.id} preference={user.travelPreference} go={go} groupId={chatGroup} setGroup={setChatGroup} />;
      case 'login': case 'register': return <SignIn key={screen.kind} create={screen.kind === 'register'} onUser={signedIn} go={go} />;
      case 'search': if(!canBook)return <Card><Copy>Select Passenger or Both in Account to book rides.</Copy></Card>;return <Rides user={user} go={go} onResultsChange={setSearchResults}/>;
      case 'rides': return <Rides user={user} mine={screen.kind === 'rides'} go={go} />;
      case 'ride': return <RideDetails id={screen.id} requestedSeats={screen.requestedSeats} user={user} go={go} onUser={setUser} />;
      case 'rideForm': if(!canOffer)return <Card><Copy>Select Driver or Both in Account to offer rides.</Copy></Card>;return <RideForm id={screen.id} go={next => setStack(previous => [...previous.slice(0, -1), next])} />;
      case 'pins': return <PinsForm id={screen.id} back={back} />;
      case 'bookings': return <Bookings go={go} />;
      case 'manifest': return <Bookings ride={screen.id} go={go} />;
      case 'booking': return user && <BookingDetails id={screen.id} user={user} go={go} />;
      case 'wallet': return user && <Wallet userId={user.id} />;
      case 'group': return user && <GroupOffers userId={user.id} openBooking={id => go({ kind: 'booking', id })} />;
      case 'notifications': return <Notifications go={go} />;
      case 'profile': return user && <Profile user={user} onUser={setUser} go={go} />;
      case 'settings': return user && <Card>
        <Copy>{user.email}</Copy><PhonePushSettings state={phonePush}/><Button label="Booking history" onPress={()=>go({kind:'bookings'})}/><Button label="Ride history" onPress={()=>go({kind:'rides'})}/>
        <Button label="Edit profile" onPress={() => go({ kind: 'profile' })} />
        {canOffer&&<Button label="My vehicles" onPress={() => go({ kind: 'vehicles' })} />}
        <Button label="Notifications" onPress={() => go({ kind: 'notifications' })} />
        <Button label="Sign out" disabled={action.busy} onPress={() => void action.run(async () => {
          await disablePhonePush().catch(()=>{});await logout(); setUser(null); setStack([home]);
        })} />
        <ErrorText message={action.error} />
      </Card>;
      case 'vehicles': return <Vehicles go={go} />;
      case 'vehicleForm': return <VehicleForm id={screen.id} back={back} />;
      default: return <>
        <Card><Copy>{demoMode ? 'Browse sample rides in the FlexiRides demo.' : 'Find and offer shared rides with FlexiRides.'}</Copy>
          {user && <Copy>Welcome, {user.fullName}.</Copy>}
          {user&&phonePush.configured&&!phonePush.enabled&&<PhonePushSettings state={phonePush}/>}
          {canBook&&<Button label="Find a ride" onPress={() => go({ kind: 'search' })} />}
          {canOffer&&<Button label="Offer a ride" onPress={() => go({ kind: 'rideForm' })} />}
        </Card>
        <Card>
          <Text accessibilityRole="header" style={styles.body}>Rentals</Text>
          <Copy>Coming soon</Copy>
          <Copy>Self-drive car and bike rentals are coming to FlexiRides.</Copy>
        </Card>
        {demoMode ? null : user ? <View style={styles.row}>

          {canOffer&&<Button label="My rides" onPress={() => go({ kind: 'rides' })} />}
          <Button label="Wallet" onPress={() => go({ kind: 'wallet' })} />
          {canBook&&<Button label="My bookings" onPress={() => go({ kind: 'bookings' })} />}


        </View> : <View style={styles.row}>
          <Button label="Sign in" onPress={() => go({ kind: 'login' })} />
          <Button label="Create account" onPress={() => go({ kind: 'register' })} />
        </View>}
        <ErrorText message={action.error} />
      </>;
    }
  }
  const key = `${stack.length}-${screen.kind}-${'id' in screen ? screen.id ?? '' : ''}`;
  useEffect(() => { scrollOffset.current = 0; }, [key]);
  return <CommunityContext.Provider value={community}><SafeAreaView edges={['top','left','right']} style={layout.surface}>
    <StatusBar barStyle="dark-content" />
    <View style={layout.header}>
      {stack.length > 1 && <Pressable accessibilityRole="button" accessibilityLabel="Back" style={layout.icon} onPress={back}>
        <Ionicons name="arrow-back" size={24} color={colors.accent} />
      </Pressable>}
      <Pressable accessibilityRole="link" accessibilityLabel="FlexiRides home" onPress={()=>{Keyboard.dismiss();setStack([home]);}} style={layout.brandGroup}>
        <Image source={require('./assets/flexirrides-icon.png')} style={layout.logo} />
        <Text accessibilityRole="header" style={layout.brand}>FlexiRides</Text>
      </Pressable>
    </View>
    {community.toast && <View style={{backgroundColor:'#EDF3FF',padding: 12,flexDirection:'row',alignItems:'center'}}><Pressable accessibilityRole="button" style={{flex:1}} onPress={()=>{const t=community.toast!;community.dismiss();if(t.link.startsWith('/chat')){setChatGroup(Number(t.link.split('group=')[1])||1);setStack([home,{kind:'chat'}]);}else if(t.link.startsWith('/rides/'))go({kind:'ride',id:t.link.split('/')[2]});}}><Text style={{fontWeight:'700'}}>{community.toast.title}</Text><Text numberOfLines={2}>{community.toast.body}</Text></Pressable><Button label="Dismiss" onPress={community.dismiss}/></View>}
    <KeyboardAvoidingView style={layout.flex} behavior="padding">
      <FieldFocus.Provider value={() => { if (Keyboard.isVisible()) requestAnimationFrame(revealField); }}>
        {screen.kind==='chat' && user?<View style={{flex:1,minHeight:0}}>{content()}</View>:<ScrollView ref={scroll} key={key} contentContainerStyle={[layout.content,screen.kind==='search'?{gap:12,paddingTop:12,paddingHorizontal:16}:{}]} keyboardShouldPersistTaps="handled"
          onLayout={() => { if (Keyboard.isVisible()) revealField(); }}
          onScroll={event => { scrollOffset.current = event.nativeEvent.contentOffset.y; }} scrollEventThrottle={16}>
          {!(screen.kind==='search'&&searchResults)&&<Text accessibilityRole="header" style={styles.title}>{!user && !publicScreens.has(screen.kind) ? titles.login : titles[screen.kind]}</Text>}
          {restoring && (screen.kind === 'home' || screen.kind === 'search') && <Copy>Reconnecting your account… You can browse rides while we connect.</Copy>}
          {restoreError && !restoring && <Card>
            <ErrorText message={restoreError} />
            <Button label="Reconnect session" onPress={() => void retrySession()} />
          </Card>}
          {content()}
        </ScrollView>}
      </FieldFocus.Provider>
      {!demoMode && !keyboardVisible && <View style={[layout.footer,{paddingBottom:Math.max(insets.bottom,4)}]}>
        {footer.filter(item=>(item.kind!=='rides'||canOffer)&&(item.kind!=='bookings'||canBook)).map(({ kind, label, icon }) => <Pressable key={kind} accessibilityRole="tab"
          accessibilityLabel={label} accessibilityState={{ selected: screen.kind === kind }} onPress={() => {
            Keyboard.dismiss();
            if(kind==='chat')setChatGroup(undefined);
            setStack(kind === 'home' ? [home] : [home, { kind }]);
          }} style={layout.tab}>
          <Ionicons accessible={false} name={icon} size={22} color={screen.kind === kind ? colors.accent : colors.muted} />
          <Text numberOfLines={1} style={{fontSize:10,lineHeight:14,fontWeight:'500',textAlign:'center',color: screen.kind === kind ? colors.accent : colors.muted }}>{label}{kind==='chat' && community.unread>0?` (${community.unread>99?'99+':community.unread})`:''}</Text>
        </Pressable>)}
      </View>}
    </KeyboardAvoidingView>
    {!demoMode&&<PermissionWelcome onNotificationsEnabled={()=>{void phonePush.enable(false);}}/>}
  </SafeAreaView></CommunityContext.Provider>;
}
export default function App() {
 const[loaded,error]=useFonts({...Ionicons.font,Inter:require('./assets/fonts/Inter-Regular.ttf'),InterSemiBold:require('./assets/fonts/Inter-SemiBold.ttf'),InterBold:require('./assets/fonts/Inter-Bold.ttf')});
 return <SafeAreaProvider>{loaded?<NativeApp/>:<SafeAreaView style={{flex:1,justifyContent:'center',padding:24,backgroundColor:'#F7F9FC'}}>{error?<Text accessibilityRole="alert">Unable to load app fonts. Please reopen the app.</Text>:<ActivityIndicator accessibilityLabel="Loading FlexiRides" color="#245EEA"/>}</SafeAreaView>}</SafeAreaProvider>;
}

const layout = StyleSheet.create({
  flex: { flex: 1 },
  surface: { flex: 1, backgroundColor: colors.background },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', padding: 12, gap: 8, backgroundColor: '#fff' },
  brandGroup: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 8 },
  logo: { width: 32, height: 32, borderRadius: 8 },
  brand: { color: colors.accent, fontSize: 24, fontWeight: '700', flexShrink: 1 },
  icon: { minWidth: 44, minHeight: 44, alignItems: 'center', justifyContent: 'center' },
  menu: { alignSelf: 'flex-end', padding: 12, gap: 8, backgroundColor: '#fff' },
  footer: { flexDirection: 'row', borderTopWidth: 1, borderColor: colors.line, backgroundColor: '#fff' },
  tab: { flex: 1, minHeight: 56, paddingHorizontal:2, alignItems: 'center', justifyContent: 'center', gap: 3 },
  content: { padding: 24, gap: 24, maxWidth: 720, width: '100%', alignSelf: 'center' },
});
