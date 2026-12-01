
import { NavLink, Outlet, useLocation } from "react-router-dom";
import {
    Activity,
    Bell,
    Boxes,
    LayoutDashboard,
    Package,
    ShoppingCart,
} from "lucide-react";

const navigation = [
    {
        label: "Overview",
        path: "/",
        icon: LayoutDashboard,
    },
    {
        label: "Products",
        path: "/products",
        icon: Package,
    },
    {
        label: "Orders",
        path: "/orders",
        icon: ShoppingCart,
    },
    {
        label: "Inventory",
        path: "/inventory",
        icon: Boxes,
    },
];

const pageTitles: Record<string, string> = {
    "/": "Overview",
    "/products": "Products",
    "/orders": "Orders",
    "/inventory": "Inventory",
};

export default function AppLayout() {
    const location = useLocation();
    const currentTitle = pageTitles[location.pathname] ?? "Dashboard";

    return (
        <div className="app-shell">
            <aside className="sidebar">
                <div className="brand">
                    <div className="brand-icon">
                        <Activity size={22} />
                    </div>

                    <div>
                        <h2>Order Engine</h2>
                        <span>Management Console</span>
                    </div>
                </div>

                <div className="sidebar-section-label">
                    WORKSPACE
                </div>

                <nav className="sidebar-nav">
                    {navigation.map((item) => {
                        const Icon = item.icon;

                        return (
                            <NavLink
                                key={item.path}
                                to={item.path}
                                end={item.path === "/"}
                                className={({ isActive }) =>
                                    `nav-link ${isActive ? "active" : ""}`
                                }
                            >
                                <Icon size={19} />
                                <span>{item.label}</span>
                            </NavLink>
                        );
                    })}
                </nav>

                <div className="sidebar-bottom">
                    <div className="system-indicator">
                        <span className="status-dot" />
                        <div>
                            <strong>Order Engine</strong>
                            <span>Local environment</span>
                        </div>
                    </div>

                    <p>Backend Management System</p>
                </div>
            </aside>

            <main className="main-area">
                <header className="topbar">
                    <div>
                        <div className="breadcrumb">
                            Workspace / <strong>{currentTitle}</strong>
                        </div>
                        <h1>{currentTitle}</h1>
                    </div>

                    <div className="topbar-actions">
                        <span className="environment-tag">
                            <span className="status-dot" />
                            Development
                        </span>

                        <button
                            type="button"
                            className="icon-button"
                            aria-label="Notifications"
                            title="Notifications"
                        >
                            <Bell size={19} />
                        </button>
                    </div>
                </header>

                <section className="page-content">
                    <Outlet />
                </section>

                <footer className="app-footer">
                    <span>Order Engine</span>
                    <span>Inventory and Order Management</span>
                </footer>
            </main>
        </div>
    );
}
