import { CATEGORIES, type Category } from '../lib/types';

export function categoryLabel(c: Category): string {
  return c === 'Masculino' ? 'Masculino ♂' : 'Feminino ♀';
}

export function CategoryPicker({ value, onChange }: { value: Category; onChange: (c: Category) => void }) {
  return (
    <div className="chips" role="radiogroup" aria-label="Categoria">
      {CATEGORIES.map((c) => (
        <button
          key={c}
          type="button"
          role="radio"
          aria-checked={value === c}
          className={`chip ${c === 'Feminino' ? 'chip-pink' : 'chip-blue'}${value === c ? ' selected' : ''}`}
          onClick={() => onChange(c)}
        >
          {categoryLabel(c)}
        </button>
      ))}
    </div>
  );
}
