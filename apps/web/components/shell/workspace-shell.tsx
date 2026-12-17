"use client";

import Link from "next/link";
import {
  Fragment,
  useCallback,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { BrandMark } from "@/components/ui/brand-mark";
import { Button } from "@/components/ui/button";
import { Icon } from "@/components/ui/icon";
import { Avatar, initialOf, toneColor } from "@/components/ui/identity";
import { ThemeSwitch } from "@/components/ui/theme-switch";
import type { Member, ProjectSummary, Session } from "@/lib/types";
import { roleLabel } from "@/lib/types";
import { QuickSearch, type QuickSearchItem } from "./quick-search";

export type Breadcrumb = {
  label: string;
  href?: string;
};

export type WorkspaceShellProps = {
  session: Session;
  projects: ProjectSummary[];
  members?: Member[];
  currentProjectId?: string;
  breadcrumbs: Breadcrumb[];
  onSwitchOrganization?: (organizationId: string) => void;
  onLogout?: () => void | Promise<void>;
  extraQuickItems?: QuickSearchItem[];
  children: ReactNode;
};

export function WorkspaceShell({
  session,
  projects,
  members,
  currentProjectId,
  breadcrumbs,
  onSwitchOrganization,
  onLogout,
  extraQuickItems,
  children,
}: WorkspaceShellProps) {
  const [navOpen, setNavOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const sidebarRef = useRef<HTMLElement>(null);
  const menuButtonRef = useRef<HTMLButtonElement>(null);
  const closeNav = useCallback(() => setNavOpen(false), []);
  const closeNavAndReturnFocus = useCallback(() => {
    setNavOpen(false);
    menuButtonRef.current?.focus();
  }, []);

  useEffect(() => {
    if (navOpen) document.body.classList.add("sidebar-open");
    else document.body.classList.remove("sidebar-open");
    return () => document.body.classList.remove("sidebar-open");
  }, [navOpen]);

  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setSearchOpen(true);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);

  useEffect(() => {
    if (!navOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") closeNavAndReturnFocus();
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [navOpen, closeNavAndReturnFocus]);

  useEffect(() => {
    if (!navOpen) return;
    const first = sidebarRef.current?.querySelector<HTMLElement>(
      "a, button, select",
    );
    first?.focus();
  }, [navOpen]);

  const quickItems: QuickSearchItem[] = [
    {
      id: "nav-projects",
      title: "项目",
      subtitle: `工作区 · ${session.organizationName}`,
      href: "/",
      icon: "i-grid",
    },
    {
      id: "nav-members",
      title: "成员",
      subtitle: `工作区 · ${session.organizationName} · 成员与邀请`,
      href: "/#members",
      icon: "i-users",
    },
    ...projects.map<QuickSearchItem>((project) => ({
      id: `project-${project.id}`,
      title: project.displayName,
      subtitle: `项目 · ${project.hostLabel} · ${
        project.latestVersionLabel
          ? `latest ${project.latestVersionLabel}`
          : "未指定 latest"
      } · ${roleLabel(project.role)}`,
      href: `/projects/${project.id}`,
      icon: "i-grid",
    })),
    ...(members ?? []).map<QuickSearchItem>((member) => ({
      id: `member-${member.userId}`,
      title: member.displayName,
      subtitle: `成员 · ${member.email} · ${roleLabel(member.orgRole)}`,
      href: "/#members",
      icon: "i-users",
    })),
    ...(extraQuickItems ?? []),
  ];

  const orgInitial = initialOf(session.organizationName, "组");
  const canSwitch = session.organizations.length > 1 && onSwitchOrganization;

  return (
    <>
      <a className="skip-link" href="#main">
        跳到主要内容
      </a>
      <div className="app">
        <aside
          ref={sidebarRef}
          className="sidebar"
          id="workspace-sidebar"
          aria-label="工作区导航"
        >
          <Link className="sidebar-brand" href="/" onClick={closeNav}>
            <BrandMark />
            <span className="brand-word">
              Fair<em>copy</em>
            </span>
          </Link>

          {canSwitch ? (
            <label
              className="org-switch"
              style={{ position: "relative", cursor: "pointer" }}
            >
              <span className="org-avatar">{orgInitial}</span>
              <span className="org-switch-text">
                <span className="org-switch-name">
                  {session.organizationName}
                </span>
                <span className="org-switch-role">
                  {roleLabel(session.orgRole)} · {session.organizations.length}{" "}
                  个组织
                </span>
              </span>
              <Icon name="i-chevron-down" size="sm" />
              <select
                aria-label="组织"
                value={session.organizationId}
                onChange={(event) =>
                  onSwitchOrganization?.(event.target.value)
                }
                style={{
                  position: "absolute",
                  inset: 0,
                  width: "100%",
                  height: "100%",
                  opacity: 0,
                  cursor: "pointer",
                }}
              >
                {session.organizations.map((organization) => (
                  <option key={organization.id} value={organization.id}>
                    {organization.name} · {roleLabel(organization.role)}
                  </option>
                ))}
              </select>
            </label>
          ) : (
            <div className="org-switch">
              <span className="org-avatar">{orgInitial}</span>
              <span className="org-switch-text">
                <span className="org-switch-name">
                  {session.organizationName}
                </span>
                <span className="org-switch-role">
                  {roleLabel(session.orgRole)}
                </span>
              </span>
            </div>
          )}

          <div className="side-section">
            <div className="side-label">工作区</div>
            <nav className="side-nav" aria-label="组织">
              <Link
                className="side-link active"
                href="/"
                aria-current={currentProjectId ? undefined : "page"}
                onClick={closeNav}
              >
                <Icon name="i-grid" />
                项目
                <span className="count">{projects.length}</span>
              </Link>
              <Link className="side-link" href="/#members" onClick={closeNav}>
                <Icon name="i-users" />
                成员
                {members ? <span className="count">{members.length}</span> : null}
              </Link>
            </nav>
          </div>

          <div className="side-section">
            <div className="side-label">项目</div>
            <div className="side-projects">
              {projects.length === 0 ? (
                <span
                  className="muted"
                  style={{ padding: "4px 10px", fontSize: "12.5px" }}
                >
                  还没有项目
                </span>
              ) : (
                projects.map((project) => (
                  <Link
                    key={project.id}
                    className={`side-project${
                      project.id === currentProjectId ? " active" : ""
                    }`}
                    href={`/projects/${project.id}`}
                    aria-current={
                      project.id === currentProjectId ? "page" : undefined
                    }
                    onClick={closeNav}
                  >
                    <span
                      className="pdot"
                      style={{ background: toneColor(project.id) }}
                    />
                    <span
                      style={{
                        overflow: "hidden",
                        textOverflow: "ellipsis",
                        whiteSpace: "nowrap",
                      }}
                    >
                      {project.displayName}
                    </span>
                    <span className="tag">
                      {project.latestVersionLabel ?? "未指定"}
                    </span>
                  </Link>
                ))
              )}
            </div>
          </div>

          <div className="sidebar-foot">
            <div className="user-card">
              <Avatar
                name={session.displayName}
                seed={session.email}
                size="sm"
              />
              <span className="user-card-text">
                <span className="user-card-name">{session.displayName}</span>
                <span className="user-card-mail">{session.email}</span>
              </span>
            </div>
            {onLogout ? (
              <Button
                variant="icon"
                aria-label="退出登录"
                title="退出登录"
                onClick={() => {
                  void onLogout();
                }}
              >
                <Icon name="i-logout" />
              </Button>
            ) : null}
          </div>
        </aside>

        <div
          className="sidebar-scrim"
          aria-hidden="true"
          onClick={closeNavAndReturnFocus}
        />

        <div className="app-main">
          <header className="topbar">
            <button
              ref={menuButtonRef}
              type="button"
              className="btn btn-icon menu-btn"
              aria-label="打开导航"
              aria-expanded={navOpen}
              aria-controls="workspace-sidebar"
              onClick={() => setNavOpen(true)}
            >
              <Icon name="i-menu" />
            </button>
            <nav className="breadcrumbs" aria-label="面包屑">
              {breadcrumbs.map((crumb, index) => (
                <Fragment key={`${crumb.label}-${index}`}>
                  {index > 0 ? <span className="sep">/</span> : null}
                  {crumb.href ? (
                    <Link href={crumb.href}>{crumb.label}</Link>
                  ) : (
                    <span className="current">{crumb.label}</span>
                  )}
                </Fragment>
              ))}
            </nav>
            <div className="topbar-spacer" />
            <button
              className="topbar-search"
              type="button"
              aria-label="快速搜索"
              onClick={() => setSearchOpen(true)}
            >
              <Icon name="i-search" size="sm" />
              <span className="label">搜索项目、成员…</span>
              <span className="kbd">⌘K</span>
            </button>
            <ThemeSwitch />
          </header>
          {children}
        </div>
      </div>
      <QuickSearch
        open={searchOpen}
        onClose={() => setSearchOpen(false)}
        items={quickItems}
      />
    </>
  );
}