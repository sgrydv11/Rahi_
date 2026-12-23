import {Icon} from '../../app/Icon';

// Update only after a replacement APK has finished and its download is verified.
export const androidRelease={
  version:'0.2.10',
  url:'https://expo.dev/artifacts/eas/l9jeN_TmvXSi-DmL_g2nyJ__0tMPVJSG_5c4xG9ERXM.apk',
};

export function AndroidDownload(){
  return <section className="android-download panel" aria-labelledby="android-download-title">
    <div><h2 id="android-download-title">Take FlexiRides with you</h2>
      <p>Android APK · Version {androidRelease.version}.</p></div>
    <a className="button" href={androidRelease.url} target="_blank" rel="noopener noreferrer">
      <Icon name="arrow-down-outline"/>Download Android APK
    </a>
  </section>;
}
