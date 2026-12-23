import {Icon} from '../../app/Icon';

// Update only after a replacement APK has finished and its download is verified.
export const androidRelease={
  version:'0.2.11',
  url:'https://expo.dev/artifacts/eas/R35vGEpKq42KsLrjVZQU5D08ZLJLEm2CKRw94rlY0oE.apk',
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
