export type OrganizationChoice = {
  id: string;
  name: string;
  role: string;
};

export type Session = {
  email: string;
  displayName: string;
  organizationId: string;
  organizationName: string;
  orgRole: string;
  organizations: OrganizationChoice[];
};

export type Member = {
  userId: string;
  email: string;
  displayName: string;
  orgRole: string;
  projectRole: string | null;
};

export type Invitation = {
  id: string;
  email: string;
  joined: boolean;
};

export type InvitationPreview = {
  id: string;
  email: string;
  organizationName: string;
};

export type ProjectSummary = {
  id: string;
  displayName: string;
  hostLabel: string;
  role: string | null;
  latestVersionLabel: string | null;
};

export type VersionState = {
  id: string;
  label: string;
  published: boolean;
  latest: boolean;
};

export type ProjectDetail = {
  id: string;
  displayName: string;
  hostLabel: string;
  role: string | null;
  versions: VersionState[];
};

export type PageItem = {
  nodeId: string;
  title: string;
  slug: string;
  body: string;
  visibility: string;
  published: boolean;
  authorName: string;
};

export type VersionPages = {
  id: string;
  label: string;
  published: boolean;
  latest: boolean;
  access: "draft" | "published";
  pages: PageItem[];
};

export type DraftPage = PageItem;

export type PortalDocument = {
  displayName: string;
  primaryColor: string | null;
  version: string;
  versions: string[];
  pages: { title: string; slug: string }[];
  page: { title: string; slug: string; body: string };
};

export function canWrite(role: string | null): boolean {
  return role === "project_admin" || role === "editor";
}

export function isAdmin(role: string | null): boolean {
  return role === "project_admin";
}

export function canManageMembers(orgRole: string | null): boolean {
  return orgRole === "owner" || orgRole === "org_admin";
}

export function canAssignProjectRoles(
  orgRole: string | null,
  projectRole: string | null,
): boolean {
  return canManageMembers(orgRole) || projectRole === "project_admin";
}

export function roleLabel(role: string | null): string {
  switch (role) {
    case "owner":
      return "拥有者";
    case "org_admin":
      return "组织管理员";
    case "project_admin":
      return "项目管理员";
    case "editor":
      return "编辑者";
    default:
      return "内部读者";
  }
}
