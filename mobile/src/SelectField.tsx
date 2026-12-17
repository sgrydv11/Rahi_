import {useState} from 'react';
import {Pressable, ScrollView, View} from 'react-native';
import {Ionicons} from '@expo/vector-icons';
import {Modal} from './AppModal';
import {Text} from './Typography';
import {Button} from './ui';

export function SelectField({label, options, value, onChange}: {
  label: string; options: {value: string; label: string}[];
  value: string; onChange: (value: string) => void;
}) {
  const [open, setOpen] = useState(false);
  const choices = options.map(option => ({...option,
    label: option.label?.trim() || option.value?.trim() || `Select ${label.toLowerCase()}`,
  })).filter((option, index, all) => all.findIndex(item => item.value === option.value) === index);
  const selected = choices.find(option => option.value === value);
  const close = () => setOpen(false);
  return <View style={{gap:7}}>
    <Text style={{fontSize:14}}>{label}</Text>
    <Pressable accessibilityRole="button" accessibilityLabel={label}
      accessibilityValue={{text:selected?.label || `Select ${label.toLowerCase()}`}}
      accessibilityState={{expanded:open}} onPress={() => setOpen(true)}
      style={{minHeight:48,borderWidth:1,borderColor:'#D5DEEA',borderRadius:12,padding:12,backgroundColor:'#fff',flexDirection:'row',alignItems:'center',gap:8}}>
      <Text numberOfLines={2} style={{flex:1,fontSize:14}}>{selected?.label || `Select ${label.toLowerCase()}`}</Text>
      <Ionicons name="chevron-down-outline" size={20} color="#245EEA"/>
    </Pressable>
    <Modal transparent visible={open} animationType="fade" onRequestClose={close}>
      <View style={{flex:1,justifyContent:'center',padding:20,backgroundColor:'#142D4E66'}}>
        <View collapsable={false} accessibilityViewIsModal
          style={{width:'100%',maxHeight:'80%',flexShrink:1,padding:16,borderRadius:16,backgroundColor:'#fff',gap:12}}>
          <Text accessibilityRole="header" style={{fontSize:18,fontWeight:'600'}}>{label}</Text>
          <ScrollView style={{flexGrow:0,flexShrink:1}} keyboardShouldPersistTaps="handled">
            {choices.length ? choices.map(option => <Pressable key={option.value}
              accessibilityRole="radio" accessibilityLabel={option.label}
              accessibilityState={{selected:value === option.value}}
              onPress={() => {onChange(option.value);close();}}
              style={{minHeight:48,padding:12,flexDirection:'row',alignItems:'center',gap:8,
                backgroundColor:value === option.value ? '#E7EEFF' : '#fff',borderRadius:8}}>
              <Text style={{flex:1,fontSize:16,lineHeight:24,color:'#142D4E'}}>{option.label}</Text>
              {value === option.value && <Ionicons name="checkmark-outline" size={20} color="#245EEA"/>}
            </Pressable>) : <Text accessibilityRole="alert">No options available.</Text>}
          </ScrollView>
          <Button variant="link" label="Close" onPress={close}/>
        </View>
      </View>
    </Modal>
  </View>;
}
