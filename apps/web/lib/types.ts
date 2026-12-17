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
  publishedAt: string | null;
  latest: boolean;
};

export type ProjectDetail = {
  id: string;
  displayName: string;
  hostLabel: string;
  role: string | null;
  primaryColor: string | null;
  logoAttachmentId: string | null;
  versions: VersionState[];
};

export type PortalConfig = {
  displayName: string;
  logoAttachmentId: string | null;
  primaryColor: string | null;
};

export type UploadedAttachment = {
  id: string;
  url: string;
};

export type LinkTargets = {
  pages: Record<string, string>;
  operations: Record<string, string>;
};

export type SearchPageHit = {
  nodeId: string;
  title: string;
  slug: string;
  versionId: string;
  versionLabel: string;
  snippet: string;
  source: string;
  url: string;
};

export type SearchOperationHit = {
  specId: string;
  method: string;
  path: string;
  operationId: string | null;
  summary: string | null;
  groupNodeId: string;
  groupTitle: string;
  groupSlug: string;
  versionId: string;
  versionLabel: string;
  snippet: string;
  source: string;
  url: string;
};

export type SearchResults = {
  pages: SearchPageHit[];
  operations: SearchOperationHit[];
  truncated: boolean;
};

export type PortalSearch = {
  version: string;
  results: SearchResults;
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

export type GroupItem = {
  nodeId: string;
  title: string;
  slug: string;
  visibility: string;
  published: boolean;
};

export type VersionPages = {
  id: string;
  label: string;
  published: boolean;
  latest: boolean;
  access: "draft" | "published";
  pages: PageItem[];
  groups: GroupItem[];
};

export type DraftPage = PageItem;

export type SpecOperation = {
  method: string;
  path: string;
  operationId: string | null;
  summary: string | null;
  description: string | null;
  tags: string[];
};

export type ParsedSpec = {
  label: string;
  operations: SpecOperation[];
};

export type SpecGroup = {
  nodeId: string;
  tag: string | null;
  title: string;
  slug: string;
};

export type ImportedSpec = {
  specId: string;
  label: string;
  operationCount: number;
  groups: SpecGroup[];
};

export type SpecSummary = {
  specId: string;
  label: string;
  operationCount: number;
  updatedAt: string;
};

export type OperationParameter = {
  name: string;
  in: string;
  required: boolean;
  description: string | null;
  type: string;
};

export type OperationField = {
  name: string;
  type: string;
  required: boolean;
  description: string | null;
};

export type OperationContent = {
  mediaType: string;
  schemaType: string;
  fields: OperationField[];
  example: string | null;
};

export type OperationRequestBody = {
  required: boolean;
  description: string | null;
  contents: OperationContent[];
};

export type OperationResponse = {
  status: string;
  description: string | null;
  contents: OperationContent[];
};

export type PortalOperation = SpecOperation & {
  anchor: string;
  parameters: OperationParameter[];
  requestBody: OperationRequestBody | null;
  responses: OperationResponse[];
};

export type PortalPage = {
  title: string;
  slug: string;
  body: string;
};

export type PortalGroup = {
  title: string;
  slug: string;
  operations: PortalOperation[];
};

export type PortalDocument = {
  displayName: string;
  primaryColor: string | null;
  logoUrl: string | null;
  version: string;
  versions: string[];
  nav: { title: string; slug: string }[];
  linkTargets: LinkTargets;
  page: PortalPage | null;
  group: PortalGroup | null;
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
