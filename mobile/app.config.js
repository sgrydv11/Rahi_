const fs=require('fs');
module.exports=({config})=>{
 const file=process.env.GOOGLE_SERVICES_JSON||(fs.existsSync('./google-services.json')?'./google-services.json':undefined);
 if(['preview','production'].includes(process.env.EAS_BUILD_PROFILE)&&(!file||!fs.existsSync(file)))throw new Error('Release builds require the Firebase configuration file. Configure GOOGLE_SERVICES_JSON as an EAS file variable.');
 return {...config,jsEngine:'hermes',android:{...config.android,allowBackup:false,...(file?{googleServicesFile:file}:{})},plugins:[...(config.plugins||[]).filter(p=>!['expo-notifications','expo-build-properties'].includes(Array.isArray(p)?p[0]:p)),['expo-build-properties',{android:{enableMinifyInReleaseBuilds:true,enableShrinkResourcesInReleaseBuilds:true,usesCleartextTraffic:false}}],['expo-contacts',{contactsPermission:'Allow FlexiRides to show saved contact names in chat. Contacts stay on your phone.'}],['expo-location',{locationWhenInUsePermission:'Allow FlexiRides to find your nearby city when you tap Use current city.'}],['expo-notifications',{color:'#245EEA',defaultChannel:'travel-updates'}]],extra:{...config.extra,pushConfigured:!!file}};
};
