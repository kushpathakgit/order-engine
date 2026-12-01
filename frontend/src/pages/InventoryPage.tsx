
import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Boxes, RefreshCw, ShieldCheck, Wrench } from "lucide-react";

import { inventoryApi } from "../api/inventoryApi";
import { queryClient } from "../api/queryClient";

export default function InventoryPage() {
    const [productIdInput, setProductIdInput] = useState("");
    const productId = Number(productIdInput);
    const validProductId =
        productIdInput.trim() !== "" &&
        Number.isInteger(productId) &&
        productId > 0;

    const reconciliationQuery = useQuery({
        queryKey: ["inventory-reconciliation", productId],
        queryFn: () => inventoryApi.reconcile(productId),
        enabled: false,
        retry: false,
    });

    const recoveryMutation = useMutation({
        mutationFn: () => inventoryApi.recover(productId),
        onSuccess: () => {
            queryClient.invalidateQueries({
                queryKey: ["inventory-reconciliation", productId],
            });
        },
    });

    const result = reconciliationQuery.data;

    return (
        <div className="page-stack">
            <div className="page-intro">
                <div>
                    <p className="eyebrow">STOCK CONSISTENCY</p>
                    <h2>Inventory</h2>
                    <p className="muted">
                        Compare PostgreSQL inventory with Redis inventory.
                    </p>
                </div>
            </div>

            <section className="panel inventory-search-panel">
                <div className="panel-heading">
                    <div>
                        <h3>Inventory Reconciliation</h3>
                        <p>Enter a product ID to inspect its inventory state.</p>
                    </div>
                    <div className="stat-icon">
                        <ShieldCheck size={20} />
                    </div>
                </div>

                <form
                    className="inventory-form"
                    onSubmit={(event) => {
                        event.preventDefault();
                        if (validProductId) {
                            reconciliationQuery.refetch();
                        }
                    }}
                >
                    <label htmlFor="productId">Product ID</label>

                    <div className="inventory-input-row">
                        <input
                            id="productId"
                            type="number"
                            min="1"
                            step="1"
                            placeholder="Enter product ID"
                            value={productIdInput}
                            onChange={(event) => setProductIdInput(event.target.value)}
                        />

                        <button
                            className="primary-button"
                            type="submit"
                            disabled={!validProductId || reconciliationQuery.isFetching}
                        >
                            <RefreshCw size={16} />
                            {reconciliationQuery.isFetching ? "Checking..." : "Reconcile"}
                        </button>
                    </div>
                </form>

                {reconciliationQuery.isError && (
                    <div className="alert alert-error">
                        Could not reconcile this product. Check the product ID and
                        backend response, then try again.
                    </div>
                )}
            </section>

            {result && (
                <>
                    <section className="stats-grid">
                        <article className="stat-card">
                            <div className="stat-card-top">
                                <span>PostgreSQL Stock</span>
                                <Boxes size={19} />
                            </div>
                            <strong className="stat-value">{result.postgresStock}</strong>
                            <span className="stat-description">Durable stock value</span>
                        </article>

                        <article className="stat-card">
                            <div className="stat-card-top">
                                <span>Active Reservations</span>
                                <Boxes size={19} />
                            </div>
                            <strong className="stat-value">
                                {result.activeReservedQuantity}
                            </strong>
                            <span className="stat-description">Reserved quantity</span>
                        </article>

                        <article className="stat-card">
                            <div className="stat-card-top">
                                <span>Expected Redis Stock</span>
                                <Boxes size={19} />
                            </div>
                            <strong className="stat-value">
                                {result.expectedRedisStock}
                            </strong>
                            <span className="stat-description">Calculated expected value</span>
                        </article>

                        <article className="stat-card">
                            <div className="stat-card-top">
                                <span>Actual Redis Stock</span>
                                <Boxes size={19} />
                            </div>
                            <strong className="stat-value">
                                {result.actualRedisStock ?? "Unavailable"}
                            </strong>
                            <span className="stat-description">Current Redis value</span>
                        </article>
                    </section>

                    <section className="panel reconciliation-panel">
                        <div className="panel-heading">
                            <div>
                                <h3>Reconciliation Result</h3>
                                <p>Product #{result.productId}</p>
                            </div>

                            <span className={`status-badge ${result.status.toLowerCase() === "match" ? "status-success" : "status-warning"}`}>
                                {result.status}
                            </span>
                        </div>

                        <p className="reconciliation-message">{result.message}</p>

                        <div className="reconciliation-details">
                            <span>Difference</span>
                            <strong>{result.difference ?? "Unavailable"}</strong>
                        </div>

                        <button
                            className="secondary-button"
                            onClick={() => recoveryMutation.mutate()}
                            disabled={recoveryMutation.isPending}
                        >
                            <Wrench size={16} />
                            {recoveryMutation.isPending
                                ? "Recovering..."
                                : "Trigger Inventory Recovery"}
                        </button>

                        {recoveryMutation.isSuccess && (
                            <div className="alert alert-success">
                                {recoveryMutation.data}
                            </div>
                        )}

                        {recoveryMutation.isError && (
                            <div className="alert alert-error">
                                Inventory recovery request failed. Check the backend logs.
                            </div>
                        )}
                    </section>
                </>
            )}

            <div className="system-note">
                Recovery is a backend operation. Use it only when reconciliation
                indicates that recovery is needed. The backend remains responsible
                for deciding how inventory is repaired.
            </div>
        </div>
    );
}
