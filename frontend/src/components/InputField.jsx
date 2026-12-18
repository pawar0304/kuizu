import './InputField.css';

const InputField = ({ label, type = 'text', id, value, onChange, placeholder, required = false, className = '', ...props }) => {
  return (
    <div className={`input-group ${className}`}>
      {label && <label htmlFor={id} className="input-label">{label}{required && <span className="required">*</span>}</label>}
      <input
        type={type}
        id={id}
        className="input-field"
        value={value}
        onChange={onChange}
        placeholder={placeholder}
        required={required}
        {...props}
      />
    </div>
  );
};

export default InputField;
