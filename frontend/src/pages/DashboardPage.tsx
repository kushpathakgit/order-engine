
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import {
    ArrowUpRight,
    Boxes,
    Package,
    ShoppingCart,
    Wallet,
} from "lucide-react";

import { productsApi } from "../api/productsApi";
import { ordersApi } from "../api/ordersApi";

function formatCurrency(value: number | string) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        maximumFractionDigits: 2,
    }).format(Number(value));
}


function StatCard({
                      title,
                      value,
                      description,
                      icon: Icon,
                  }: {
    title: string;
    value: string;
    description: string;
    icon: typeof Package;
}) {
    return (
        <article className="stat-card">
            <div className="stat-card-top">
                <span>{title}</span>
                <div className="stat-icon">
                    <Icon size={20} />
                </div>
            </div>

            <strong className="stat-value">{value}</strong>
            <span className="stat-description">{description}</span>
        </article>
    );
}

export default function DashboardPage() {
    const productsQuery = useQuery({
        queryKey: ["products", 0, 100],
        queryFn: () => productsApi.getAll({ page: 0, size: 100 }),
    });

    const ordersQuery = useQuery({
        queryKey: ["orders"],
        queryFn: ordersApi.getAll,
    });

    const products = productsQuery.data?.content ?? [];
    const orders = ordersQuery.data ?? [];

    const totalStock = products.reduce(
        (total, product) => total + product.availableStock,
        0
    );

    const totalOrderValue = orders.reduce(
        (total, order) => total + Number(order.totalAmount),
        0
    );

    const isLoading = productsQuery.isPending || ordersQuery.isPending;
    const hasError = productsQuery.isError || ordersQuery.isError;

    return (
        <div className="dashboard">
            <div className="welcome-section">
                <div>
                    <p className="eyebrow">OPERATIONS OVERVIEW</p>
                    <h2>Welcome to your control center.</h2>
                    <p className="muted">
                        Monitor products, orders and inventory from one place.
                    </p>
                </div>

                <div className="live-tag">
                    <span className="status-dot" />
                    Live API data
                </div>
            </div>

            {hasError && (
                <div className="alert alert-error">
                    Could not load all dashboard data. Check that the backend
                    is running and reachable.
                    {productsQuery.isError && (
                        <button onClick={() => productsQuery.refetch()}>
                            Retry products
                        </button>
                    )}
                    {ordersQuery.isError && (
                        <button onClick={() => ordersQuery.refetch()}>
                            Retry orders
                        </button>
                    )}
                </div>
            )}

            <div className="stats-grid">
                <StatCard
                    title="Total Products"
                    value={isLoading ? "..." : String(productsQuery.data?.totalElements ?? 0)}
                    description="Products in the catalogue"
                    icon={Package}
                />

                <StatCard
                    title="Total Orders"
                    value={isLoading ? "..." : String(orders.length)}
                    description="Orders returned by the backend"
                    icon={ShoppingCart}
                />

                <StatCard
                    title="Available Stock"
                    value={isLoading ? "..." : totalStock.toLocaleString("en-IN")}
                    description="Stock across the loaded products"
                    icon={Boxes}
                />

                <StatCard
                    title="Order Value"
                    value={isLoading ? "..." : formatCurrency(totalOrderValue)}
                    description="Sum of returned order totals"
                    icon={Wallet}
                />
            </div>

            <div className="dashboard-grid">
                <section className="panel recent-orders-panel">
                    <div className="panel-heading">
                        <div>
                            <h3>Recent Orders</h3>
                            <p>Latest orders returned by the API</p>
                        </div>
                        <Link to="/orders" className="text-link">
                            View all <ArrowUpRight size={15} />
                        </Link>
                    </div>

                    {ordersQuery.isPending ? (
                        <div className="empty-state">Loading orders...</div>
                    ) : orders.length === 0 ? (
                        <div className="empty-state">
                            <ShoppingCart size={25} />
                            <strong>No orders yet</strong>
                            <span>Confirmed reservations will create orders.</span>
                        </div>
                    ) : (
                        <div className="table-wrapper">
                            <table>
                                <thead>
                                <tr>
                                    <th>Order</th>
                                    <th>Product</th>
                                    <th>Quantity</th>
                                    <th>Total</th>
                                    <th>Status</th>
                                </tr>
                                </thead>

                                <tbody>
                                {[...orders].reverse().slice(0, 5).map((order) => (
                                    <tr key={order.orderId}>
                                        <td>#{order.orderId}</td>
                                        <td>{order.productName}</td>
                                        <td>{order.quantity}</td>
                                        <td>{formatCurrency(order.totalAmount)}</td>
                                        <td>
                                                <span className="status-badge">
                                                    {order.status}
                                                </span>
                                        </td>
                                    </tr>
                                ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </section>

                <section className="panel system-panel">
                    <div className="panel-heading">
                        <div>
                            <h3>System Overview</h3>
                            <p>Application data connectivity</p>
                        </div>
                    </div>

                    <div className="system-row">
                        <div className="system-row-icon">
                            <Package size={18} />
                        </div>
                        <div>
                            <strong>Product API</strong>
                            <span>GET /api/products</span>
                        </div>
                        <span className={`connection-state ${productsQuery.isSuccess ? "connected" : productsQuery.isError ? "disconnected" : ""}`}>
                            {productsQuery.isPending ? "Loading" : productsQuery.isSuccess ? "Connected" : "Error"}
                        </span>
                    </div>

                    <div className="system-row">
                        <div className="system-row-icon">
                            <ShoppingCart size={18} />
                        </div>
                        <div>
                            <strong>Order API</strong>
                            <span>GET /api/orders</span>
                        </div>
                        <span className={`connection-state ${ordersQuery.isSuccess ? "connected" : ordersQuery.isError ? "disconnected" : ""}`}>
                            {ordersQuery.isPending ? "Loading" : ordersQuery.isSuccess ? "Connected" : "Error"}
                        </span>
                    </div>

                    <div className="system-note">
                        These indicators verify API responses, not the health
                        of individual PostgreSQL, Redis or Kafka services.
                    </div>
                </section>
            </div>

            <section className="panel product-overview">
                <div className="panel-heading">
                    <div>
                        <h3>Product Overview</h3>
                        <p>Products with the lowest available stock first</p>
                    </div>
                    <Link to="/products" className="text-link">
                        Manage products <ArrowUpRight size={15} />
                    </Link>
                </div>

                {productsQuery.isPending ? (
                    <div className="empty-state">Loading products...</div>
                ) : products.length === 0 ? (
                    <div className="empty-state">No products found.</div>
                ) : (
                    <div className="table-wrapper">
                        <table>
                            <thead>
                            <tr>
                                <th>Product</th>
                                <th>Product ID</th>
                                <th>Price</th>
                                <th>Available Stock</th>
                            </tr>
                            </thead>

                            <tbody>
                            {[...products]
                                .sort((a, b) => a.availableStock - b.availableStock)
                                .slice(0, 5)
                                .map((product) => (
                                    <tr key={product.id}>
                                        <td className="product-name">{product.name}</td>
                                        <td>#{product.id}</td>
                                        <td>{formatCurrency(product.price)}</td>
                                        <td>
                                                <span className={product.availableStock < 5 ? "low-stock" : ""}>
                                                    {product.availableStock}
                                                </span>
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
