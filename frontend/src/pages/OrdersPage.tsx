
import { useQuery } from "@tanstack/react-query";
import { RefreshCw, ShoppingCart } from "lucide-react";

import { ordersApi } from "../api/ordersApi";

function formatCurrency(value: number | string) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        maximumFractionDigits: 2,
    }).format(Number(value));
}

export default function OrdersPage() {
    const query = useQuery({
        queryKey: ["orders"],
        queryFn: ordersApi.getAll,
    });

    if (query.isPending) {
        return <div className="page-loading">Loading orders...</div>;
    }

    if (query.isError) {
        return (
            <div className="alert alert-error">
                Failed to load orders.
                <button onClick={() => query.refetch()}>Retry</button>
            </div>
        );
    }

    const orders = query.data;

    return (
        <div className="page-stack">
            <div className="page-intro">
                <div>
                    <p className="eyebrow">TRANSACTION MANAGEMENT</p>
                    <h2>Orders</h2>
                    <p className="muted">
                        Review orders created through confirmed reservations.
                    </p>
                </div>

                <button
                    className="secondary-button"
                    onClick={() => query.refetch()}
                    disabled={query.isFetching}
                >
                    <RefreshCw size={16} />
                    Refresh
                </button>
            </div>

            <div className="stats-grid stats-grid-small">
                <article className="stat-card">
                    <div className="stat-card-top">
                        <span>Total Orders</span>
                        <ShoppingCart size={19} />
                    </div>
                    <strong className="stat-value">{orders.length}</strong>
                    <span className="stat-description">Orders returned by backend</span>
                </article>

                <article className="stat-card">
                    <div className="stat-card-top">
                        <span>Total Order Value</span>
                        <ShoppingCart size={19} />
                    </div>
                    <strong className="stat-value">
                        {formatCurrency(
                            orders.reduce(
                                (total, order) => total + Number(order.totalAmount),
                                0
                            )
                        )}
                    </strong>
                    <span className="stat-description">Sum of returned order totals</span>
                </article>
            </div>

            <section className="panel">
                <div className="panel-heading">
                    <div>
                        <h3>Order History</h3>
                        <p>Orders persisted by the backend</p>
                    </div>
                </div>

                {orders.length === 0 ? (
                    <div className="empty-state">
                        <ShoppingCart size={26} />
                        <strong>No orders found</strong>
                        <span>
                            Orders appear here after a reservation is confirmed.
                        </span>
                    </div>
                ) : (
                    <div className="table-wrapper">
                        <table>
                            <thead>
                            <tr>
                                <th>Order ID</th>
                                <th>Product</th>
                                <th>Quantity</th>
                                <th>Unit Price</th>
                                <th>Total</th>
                                <th>Status</th>
                                <th>Created</th>
                            </tr>
                            </thead>

                            <tbody>
                            {[...orders].reverse().map((order) => (
                                <tr key={order.orderId}>
                                    <td>#{order.orderId}</td>
                                    <td className="product-name">{order.productName}</td>
                                    <td>{order.quantity}</td>
                                    <td>{formatCurrency(order.unitPrice)}</td>
                                    <td>{formatCurrency(order.totalAmount)}</td>
                                    <td>
                                            <span className="status-badge">
                                                {order.status}
                                            </span>
                                    </td>
                                    <td>
                                        {new Date(order.createdAt).toLocaleString("en-IN")}
                                    </td>
                                </tr>
                            ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>
        </div>
    );
}
