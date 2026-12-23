import { Platform } from 'react-native';
import {useEffect,useState} from 'react';
import { googleConfig, googleConsentRequired, loginWithGoogle, type Preference, type User } from './api';
import {LegalChecks} from './LegalChecks';
import { Button,Copy } from './ui';

export function GoogleSignIn({preference,busy,run,onUser,consent}:{preference:Preference;consent?:{acceptedTerms:boolean;acceptedPrivacy:boolean};busy:boolean;run:(action:()=>Promise<void>)=>Promise<void>;onUser:(user:User)=>void}) {
  const[pending,setPending]=useState<string|null>(null),[terms,setTerms]=useState(false),[privacy,setPrivacy]=useState(false);
  useEffect(()=>{if(!pending)return;const timer=setTimeout(()=>setPending(null),300000);return()=>clearTimeout(timer);},[pending]);
  if(Platform.OS!=='android')return null;
  async function complete(credential:string){
    try{const user=await loginWithGoogle(credential,preference,consent||{acceptedTerms:terms,acceptedPrivacy:privacy});setPending(null);onUser(user);}
    catch(error){if(!consent&&googleConsentRequired(error)){setPending(credential);return;}throw error;}
  }
  async function signIn() {
    const {clientId}=await googleConfig();
    if(!clientId)throw new Error('Google sign-in needs setup. Please use password or email code for now.');
    // Load only on demand so an older binary/Expo Go still opens password login.
    let sdk:typeof import('@react-native-google-signin/google-signin');
    try {sdk=await import('@react-native-google-signin/google-signin');}
    catch {throw new Error('Install the latest Android build to use Google sign-in.');}
    try {
      sdk.GoogleSignin.configure({webClientId:clientId,offlineAccess:false});
      await sdk.GoogleSignin.hasPlayServices({showPlayServicesUpdateDialog:true});
      const response=await sdk.GoogleSignin.signIn();
      if(!sdk.isSuccessResponse(response))return;
      if(!response.data.idToken)throw new Error('Google did not return an identity token. Check the Web client ID setup.');
      await complete(response.data.idToken);
    } catch(error) {
      if(sdk.isErrorWithCode(error)) {
        if(error.code===sdk.statusCodes.SIGN_IN_CANCELLED)return;
        if(error.code===sdk.statusCodes.IN_PROGRESS)throw new Error('Google sign-in is already open.');
        if(error.code===sdk.statusCodes.PLAY_SERVICES_NOT_AVAILABLE)throw new Error('Update Google Play services on this phone and try again.');
        if(error.code==='10' || error.code==='DEVELOPER_ERROR')throw new Error('Google Android setup is incomplete. Register this APK signing SHA-1 and com.hoopr.app in Google Cloud.');
      }
      throw error;
    }
  }
  if(pending)return <><Copy>Your Google email is verified. Review both policies to finish creating your account here. No password is needed.</Copy><LegalChecks terms={terms} privacy={privacy} setTerms={setTerms} setPrivacy={setPrivacy} disabled={busy}/><Button label="Agree and continue with Google" disabled={busy||!terms||!privacy} onPress={()=>void run(()=>complete(pending))}/><Button variant="link" label="Cancel Google sign-in" disabled={busy} onPress={()=>{setPending(null);setTerms(false);setPrivacy(false);}}/></>;
  return <Button label="Continue with Google" disabled={busy} onPress={()=>void run(signIn)}/>;
}
