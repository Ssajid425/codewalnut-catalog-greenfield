import { formatPriceCents } from '../../lib/format.js';
import { CATEGORY_LABELS } from './constants.js';

/**
 * @param {{ products: Array<{id: string, name: string, category: string, priceCents: number}>,
 *           canHide: boolean, hidingId?: string, hideDisabled: boolean, onHide: (product) => void }} props
 */
export default function ProductTable({ products, canHide, hidingId, hideDisabled, onHide }) {
  return (
    <div className="table-responsive">
      <table className="table table-striped table-hover align-middle mb-0">
        <caption className="visually-hidden">Search results</caption>
        <thead>
          <tr>
            <th scope="col">ID</th>
            <th scope="col">Name</th>
            <th scope="col">Category</th>
            <th scope="col" className="text-end">Price</th>
            {canHide && <th scope="col" className="text-end">Actions</th>}
          </tr>
        </thead>
        <tbody>
          {products.map((product) => (
            <tr key={product.id}>
              <td className="font-monospace small text-nowrap">{product.id}</td>
              <td>{product.name}</td>
              <td>{CATEGORY_LABELS[product.category] ?? product.category}</td>
              <td className="text-end text-nowrap">{formatPriceCents(product.priceCents)}</td>
              {canHide && (
                <td className="text-end">
                  <button
                    type="button"
                    className="btn btn-sm btn-outline-danger"
                    aria-label={`Hide ${product.name} (${product.id})`}
                    disabled={hideDisabled}
                    onClick={() => onHide(product)}
                  >
                    {hidingId === product.id ? 'Hiding…' : 'Hide'}
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
