import {Modal as NativeModal, Platform, type ModalProps} from 'react-native';

// Android dialogs use a separate window; avoid a transient fade layer.
export function Modal(props: ModalProps) {
  return <NativeModal {...props} hardwareAccelerated
    animationType={Platform.OS === 'android' ? 'none' : props.animationType} />;
}
