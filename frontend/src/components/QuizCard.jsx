import './QuizCard.css';

const QuizCard = ({ title, description, badge, onClick, children, className = '' }) => {
  return (
    <div className={`quiz-card ${className}`} onClick={onClick}>
      {badge && <div className="quiz-card-badge">{badge}</div>}
      <div className="quiz-card-content">
        <h3 className="quiz-card-title">{title}</h3>
        {description && <p className="quiz-card-desc">{description}</p>}
        {children}
      </div>
    </div>
  );
};

export default QuizCard;
