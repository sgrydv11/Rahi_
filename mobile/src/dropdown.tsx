import {SelectField} from './SelectField';

export function Dropdown({label, values, selected, change}: {
  label: string; values: string[]; selected: string; change: (value: string) => void;
}) {
  const options = [{value:'',label:'Any'}, ...[...new Set(values.map(value => value.trim()).filter(Boolean))]
    .map(value => ({value,label:value}))];
  return <SelectField label={label} options={options} value={selected} onChange={change}/>;
}
