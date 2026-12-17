#!/usr/bin/env python3
"""根据当前项目源码生成 Faircopy 的 OpenAPI 3 文档。

脚本扫描 apps/server 中的 Controller、模块中的 Java record，以及 ApiExceptionHandler
定义的错误响应，生成：
  - docs/openapi/faircopy.yaml
  - docs/openapi/faircopy.json

路由、HTTP 方法、路径/查询参数、请求体、成功响应与 Schema 结构均来自 Java 源码；
接口说明、示例与错误码列表等无法从源码推导的展示信息保存在 META 中。
新接口即使没有 META 条目也会生成基础文档。

用法：
  scripts/update-openapi.py          # 生成并覆盖 YAML 与 JSON
  scripts/update-openapi.py --check  # 只校验现有文件是否与源码生成结果一致
"""

from __future__ import annotations

import argparse
import copy
import json
import os
import re
import sys
import tempfile
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
YAML_PATH = ROOT / "docs" / "openapi" / "faircopy.yaml"
JSON_PATH = ROOT / "docs" / "openapi" / "faircopy.json"
SERVER_DIR = ROOT / "apps" / "server" / "src" / "main" / "java"
MODULES_DIR = ROOT / "modules"

HTTP_METHODS = {"get", "put", "post", "delete", "options", "head", "patch", "trace"}
SCALAR_TYPES = {
    "String": {"type": "string"},
    "UUID": {"type": "string", "format": "uuid"},
    "OffsetDateTime": {"type": "string", "format": "date-time"},
    "Instant": {"type": "string", "format": "date-time"},
    "LocalDate": {"type": "string", "format": "date"},
    "boolean": {"type": "boolean"},
    "Boolean": {"type": "boolean"},
    "int": {"type": "integer"},
    "Integer": {"type": "integer"},
    "long": {"type": "integer", "format": "int64"},
    "Long": {"type": "integer", "format": "int64"},
    "double": {"type": "number"},
    "Double": {"type": "number"},
    "float": {"type": "number"},
    "Float": {"type": "number"},
    "InputStreamResource": {"type": "string", "format": "binary"},
}

META = {'info': {'title': 'Faircopy API',
          'description': '当前项目（Faircopy）服务端 HTTP API 的 OpenAPI 3 描述。\n'
                         '\n'
                         'API 按 Host 分成两个面：\n'
                         '- **工作区**：平台主机（本地为 `localhost:8088`），提供账号、组织、项目、页面、规格导入、搜索与附件上传。\n'
                         '- **公开门户**：项目子域名 `{hostLabel}.平台域名`，匿名读取已发布且公开的内容，未知或不可见内容统一返回 404。\n'
                         '\n'
                         '工作区接口使用 `fc_session` HttpOnly Cookie 认证，登录或注册成功后由响应 `Set-Cookie` 写入。\n',
          'version': '1.0.0'},
 'servers': {'workspace_only': [{'url': 'http://localhost:8088', 'description': '工作区（平台主机）'}],
             'portal': [{'url': 'http://{hostLabel}.localhost:8088',
                         'description': '公开门户（项目子域名）',
                         'variables': {'hostLabel': {'default': 'docs', 'description': '项目主机标签'}}}],
             'attachment_download': [{'url': 'http://localhost:8088', 'description': '工作区（需会话）'},
                                     {'url': 'http://{hostLabel}.localhost:8088',
                                      'description': '公开门户（匿名可读）',
                                      'variables': {'hostLabel': {'default': 'docs', 'description': '项目主机标签'}}}]},
 'tags': [{'name': 'account', 'description': '账号与会话'},
          {'name': 'members', 'description': '组织与成员'},
          {'name': 'projects', 'description': '项目与版本'},
          {'name': 'pages', 'description': '页面、可见性与发布'},
          {'name': 'specs', 'description': 'OpenAPI 规格导入'},
          {'name': 'search', 'description': '搜索'},
          {'name': 'attachments', 'description': '附件'},
          {'name': 'portal', 'description': '公开门户'}],
 'security_schemes': {'cookieAuth': {'type': 'apiKey',
                                     'in': 'cookie',
                                     'name': 'fc_session',
                                     'description': '登录或注册后写入的 HttpOnly 会话 Cookie'}},
 'responses': {'BadRequest': {'description': '请求参数不合法（`error` 为 `invalid`）',
                              'content': {'application/json': {'schema': {'$ref': '#/components/schemas/Error'},
                                                               'example': {'error': 'invalid', 'message': '请填写项目名称'}}}},
               'Unauthorized': {'description': '未登录或会话失效',
                                'content': {'application/json': {'schema': {'$ref': '#/components/schemas/Error'},
                                                                 'example': {'error': 'unauthorized'}}}},
               'Forbidden': {'description': '当前角色无权执行该操作',
                             'content': {'application/json': {'schema': {'$ref': '#/components/schemas/Error'},
                                                              'example': {'error': 'forbidden'}}}},
               'NotFound': {'description': '资源不存在或当前主体不可见',
                            'content': {'application/json': {'schema': {'$ref': '#/components/schemas/Error'},
                                                             'example': {'error': 'not_found'}}}},
               'Conflict': {'description': '与现有数据冲突（例如主机标签已被占用、邮箱已是成员）',
                            'content': {'application/json': {'schema': {'$ref': '#/components/schemas/Error'},
                                                             'example': {'error': 'conflict',
                                                                         'message': '这个主机标签已经有人使用'}}}},
               'SpecRejected': {'description': '请求不合法或 OpenAPI 解析失败（解析失败时带 `errors` 列表）',
                                'content': {'application/json': {'schema': {'oneOf': [{'$ref': '#/components/schemas/Error'},
                                                                                      {'$ref': '#/components/schemas/SpecRejection'}]}}}}},
 'controller_tags': {'AccountController': 'account',
                     'MemberController': 'members',
                     'ProjectController': 'projects',
                     'SpecController': 'specs',
                     'SearchController': 'search',
                     'AttachmentController': 'attachments',
                     'PortalController': 'portal'},
 'parameters': {'projectId': {'description': '项目 ID'},
                'versionId': {'description': '版本 ID'},
                'nodeId': {'description': '节点 ID（页面或 API 分组）'},
                'userId': {'description': '用户 ID'},
                'invitationId': {'description': '邀请 ID'},
                'attachmentId': {'description': '附件 ID'},
                'slug': {'description': '页面或 API 分组的 slug'}},
 'query_parameters': {'version': {'description': '已发布版本标签；省略时使用项目 latest 指向的已发布版本',
                                  'schema': {'type': 'string', 'example': 'v1'}},
                      'q': {'description': '搜索关键词'},
                      'projectId': {'description': '附件所属项目 ID',
                                    'required': True,
                                    'schema': {'type': 'string', 'format': 'uuid'}}},
 'operations': {'HealthController.health': {'operationId': 'getHealth',
                                            'tags': [],
                                            'summary': '健康检查',
                                            'description': '无标签操作，返回服务状态。',
                                            'success_description': '服务健康',
                                            'success_example': {'status': 'ok'},
                                            'errors': []},
                'AccountController.surface': {'operationId': 'getSurface',
                                              'tags': ['account'],
                                              'summary': '当前主机面',
                                              'description': '根据请求 Host 判断当前访问的是工作区还是公开门户。',
                                              'success_description': '主机面',
                                              'success_schema': 'SurfaceResponse',
                                              'success_example': {'surface': 'workspace'},
                                              'errors': []},
                'AccountController.register': {'operationId': 'register',
                                               'tags': ['account'],
                                               'summary': '注册并创建组织，或通过邀请注册',
                                               'description': '提供 `invitationId` 时接受邀请并加入对应组织；否则创建新组织，创建者成为 `owner`。\n'
                                                              '成功后写入会话 Cookie `fc_session`。\n',
                                               'request_example': {'email': 'owner@example.com',
                                                                   'password': 'password123',
                                                                   'displayName': '张三',
                                                                   'organizationName': '示例团队'},
                                               'success_description': '注册成功并建立会话',
                                               'success_headers': {'Set-Cookie': {'description': '会话 Cookie '
                                                                                                 '`fc_session`',
                                                                                  'schema': {'type': 'string'}}},
                                               'errors': ['400', '404', '409']},
                'AccountController.login': {'operationId': 'login',
                                            'tags': ['account'],
                                            'summary': '登录',
                                            'description': '使用邮箱和密码登录，成功后写入会话 Cookie `fc_session`，默认进入排序最靠前的组织。',
                                            'request_example': {'email': 'owner@example.com',
                                                                'password': 'password123'},
                                            'success_description': '登录成功并建立会话',
                                            'success_headers': {'Set-Cookie': {'description': '会话 Cookie `fc_session`',
                                                                               'schema': {'type': 'string'}}},
                                            'errors': ['400', '401']},
                'AccountController.logout': {'operationId': 'logout',
                                             'tags': ['account'],
                                             'summary': '退出登录',
                                             'description': '删除当前会话并清空会话 Cookie。',
                                             'success_description': '已退出登录',
                                             'errors': []},
                'AccountController.me': {'operationId': 'getMe',
                                         'tags': ['account'],
                                         'summary': '当前会话信息',
                                         'success_description': '当前用户、当前组织与可切换组织列表',
                                         'errors': ['401']},
                'MemberController.organizations': {'operationId': 'listOrganizations',
                                                   'tags': ['members'],
                                                   'summary': '我的组织列表',
                                                   'success_description': '当前用户加入的组织',
                                                   'errors': ['401']},
                'MemberController.switchOrganization': {'operationId': 'switchOrganization',
                                                        'tags': ['members'],
                                                        'summary': '切换当前组织',
                                                        'description': '将当前会话切换到指定组织，并返回新的会话信息与组织列表。',
                                                        'request_example': {'organizationId': '3f1c2a9e-7b64-4d5e-9c1a-2b8e6f4d0a11'},
                                                        'success_description': '切换后的会话信息',
                                                        'errors': ['400', '401', '404']},
                'MemberController.members': {'operationId': 'listMembers',
                                             'tags': ['members'],
                                             'summary': '组织成员列表',
                                             'success_description': '当前组织的成员',
                                             'errors': ['401', '404']},
                'MemberController.invite': {'operationId': 'inviteMember',
                                            'tags': ['members'],
                                            'summary': '邀请成员加入组织',
                                            'description': '已有账号的邮箱会直接加入组织（`joined=true`）；否则生成待接受的邀请链接。',
                                            'request_example': {'email': 'member@example.com'},
                                            'success_description': '邀请结果',
                                            'errors': ['400', '401', '403', '409']},
                'MemberController.invitation': {'operationId': 'getInvitation',
                                                'tags': ['members'],
                                                'summary': '查看邀请详情',
                                                'description': '匿名可读，用于邀请注册页展示目标邮箱与组织名称。已接受、已删除或不存在时返回 404。',
                                                'success_description': '待接受的邀请',
                                                'errors': ['404']},
                'MemberController.remove': {'operationId': 'removeMember',
                                            'tags': ['members'],
                                            'summary': '移除组织成员',
                                            'description': '仅组织拥有者与组织管理员可调用；移除后该成员在该组织的会话立即失效，内容保留。',
                                            'success_description': '已移除',
                                            'errors': ['400', '401', '403', '404']},
                'MemberController.transfer': {'operationId': 'transferOwnership',
                                              'tags': ['members'],
                                              'summary': '转让组织所有权',
                                              'description': '仅组织拥有者可调用；原拥有者变为 `org_admin`，目标成员变为 `owner`。',
                                              'request_example': {'userId': '8a4d9c2b-1e3f-4a5b-9c6d-7e8f9a0b1c2d'},
                                              'success_description': '已转让',
                                              'errors': ['400', '401', '403', '404']},
                'ProjectController.list': {'operationId': 'listProjects',
                                           'tags': ['projects'],
                                           'summary': '项目列表',
                                           'success_description': '当前组织内当前用户可见的项目',
                                           'errors': ['401']},
                'ProjectController.create': {'operationId': 'createProject',
                                             'tags': ['projects'],
                                             'summary': '创建项目',
                                             'description': '仅组织拥有者与组织管理员可调用；创建者成为该项目的 `project_admin`，默认导航策略为 '
                                                            '`by_tag`。',
                                             'request_example': {'name': '示例文档', 'hostLabel': 'docs'},
                                             'success_description': '创建成功的项目',
                                             'errors': ['400', '401', '403', '409']},
                'ProjectController.get': {'operationId': 'getProject',
                                          'tags': ['projects'],
                                          'summary': '项目详情',
                                          'success_description': '项目详情与版本列表',
                                          'errors': ['401', '404']},
                'MemberController.projectMembers': {'operationId': 'listProjectMembers',
                                                    'tags': ['members'],
                                                    'summary': '项目成员列表',
                                                    'success_description': '当前组织的成员及其在本项目的角色',
                                                    'errors': ['401', '404']},
                'MemberController.assignRole': {'operationId': 'assignProjectRole',
                                                'tags': ['members'],
                                                'summary': '指定项目角色',
                                                'description': '项目管理员可指定；`reader` 会移除项目角色记录，目标保持组织成员身份。',
                                                'request_example': {'role': 'editor'},
                                                'success_description': '已更新项目角色',
                                                'errors': ['400', '401', '403', '404']},
                'ProjectController.addVersion': {'operationId': 'createVersion',
                                                 'tags': ['projects'],
                                                 'summary': '创建版本',
                                                 'description': '仅项目管理员可调用；新版本尚未发布，不是 `latest`。',
                                                 'request_example': {'label': 'v1'},
                                                 'success_description': '创建的版本',
                                                 'errors': ['400', '401', '403', '404']},
                'ProjectController.latest': {'operationId': 'setLatestVersion',
                                             'tags': ['projects'],
                                             'summary': '指定对外默认版本 latest',
                                             'description': '仅项目管理员可调用；只能指向已经发布过的版本，发布新版本不会自动切换 latest。',
                                             'request_example': {'versionId': '1b2c3d4e-5f60-4718-9a2b-3c4d5e6f7081'},
                                             'success_description': '已更新 latest',
                                             'errors': ['400', '401', '403', '404']},
                'ProjectController.navPolicy': {'operationId': 'updateNavPolicy',
                                                'tags': ['projects'],
                                                'summary': '更新导航结构策略',
                                                'description': '仅项目管理员可调用。决定后续 OpenAPI 导入按 tag 分组还是整份规格一组。',
                                                'request_example': {'policy': 'by_tag'},
                                                'success_description': '已更新导航结构策略',
                                                'errors': ['400', '401', '403', '404']},
                'ProjectController.portal': {'operationId': 'updatePortalSettings',
                                             'tags': ['projects'],
                                             'summary': '更新门户外观',
                                             'description': '仅项目管理员可调用；只修改门户名称、Logo 附件与主色，不修改主机标签。',
                                             'request_example': {'displayName': '示例文档',
                                                                 'logoAttachmentId': None,
                                                                 'primaryColor': '#4f46e5'},
                                             'success_description': '更新后的门户配置',
                                             'errors': ['400', '401', '403', '404']},
                'SearchController.workspace': {'operationId': 'searchWorkspace',
                                               'tags': ['search'],
                                               'summary': '工作区搜索',
                                               'description': '限当前项目，仍受角色限制：编辑者与项目管理员可搜到草稿，内部读者只搜已发布内容。',
                                               'success_description': '搜索结果',
                                               'errors': ['401', '404']},
                'ProjectController.version': {'operationId': 'getVersion',
                                              'tags': ['pages'],
                                              'summary': '读取版本页面树',
                                              'description': '写角色看到草稿视图（`access=draft`），内部读者看到已发布视图（`access=published`）。',
                                              'success_description': '版本页面与分组',
                                              'errors': ['401', '404']},
                'ProjectController.publish': {'operationId': 'publishVersion',
                                              'tags': ['pages'],
                                              'summary': '发布整个版本',
                                              'description': '编辑者与项目管理员可调用；把该版本当前全部草稿提升为已发布快照，同时冻结规格副本。',
                                              'success_description': '已发布',
                                              'errors': ['401', '403', '404']},
                'ProjectController.createPage': {'operationId': 'createPage',
                                                 'tags': ['pages'],
                                                 'summary': '新建页面草稿',
                                                 'description': '仅编辑者与项目管理员可调用；新节点默认可见性为 `internal`。',
                                                 'request_example': {'title': '快速开始',
                                                                     'slug': 'quickstart',
                                                                     'body': '# 快速开始\n\n欢迎使用 Faircopy。'},
                                                 'success_description': '新建的页面草稿',
                                                 'errors': ['400', '401', '403', '404']},
                'ProjectController.preview': {'operationId': 'getPageDraft',
                                              'tags': ['pages'],
                                              'summary': '预览页面草稿',
                                              'description': '仅编辑者与项目管理员可调用，返回草稿正文。',
                                              'success_description': '页面草稿',
                                              'errors': ['401', '403', '404']},
                'ProjectController.updatePage': {'operationId': 'updatePage',
                                                 'tags': ['pages'],
                                                 'summary': '更新页面草稿',
                                                 'description': '仅编辑者与项目管理员可调用；只写草稿，不改变已发布快照。',
                                                 'success_description': '更新后的页面草稿',
                                                 'errors': ['400', '401', '403', '404']},
                'ProjectController.visibility': {'operationId': 'setPageVisibility',
                                                 'tags': ['pages'],
                                                 'summary': '设置节点可见性',
                                                 'description': '仅项目管理员可调用；`internal` 仅内部可见，`public` 在发布后进入公开门户。',
                                                 'request_example': {'visibility': 'public'},
                                                 'success_description': '已更新可见性',
                                                 'errors': ['400', '401', '403', '404']},
                'ProjectController.unpublish': {'operationId': 'unpublishPage',
                                                'tags': ['pages'],
                                                'summary': '下线节点',
                                                'description': '仅项目管理员可调用；撤下已发布快照，节点回到草稿，正文保留。',
                                                'success_description': '已下线',
                                                'errors': ['401', '403', '404']},
                'ProjectController.publishedPage': {'operationId': 'getPublishedPage',
                                                    'tags': ['pages'],
                                                    'summary': '读取已发布节点快照',
                                                    'description': '组织成员可读取内部与公开的已发布快照；未发布或不存在返回 404。',
                                                    'success_description': '已发布页面快照',
                                                    'errors': ['401', '404']},
                'ProjectController.linkTargets': {'operationId': 'getLinkTargets',
                                                  'tags': ['pages'],
                                                  'summary': '当前版本的文档链接目标',
                                                  'description': '返回当前版本可解析的页面与 API 操作链接目标，供编辑器渲染与校验文档链接。',
                                                  'success_description': '链接目标映射',
                                                  'errors': ['401', '403', '404']},
                'SpecController.list': {'operationId': 'listSpecs',
                                        'tags': ['specs'],
                                        'summary': '版本下的规格列表',
                                        'success_description': '当前版本已导入的规格',
                                        'errors': ['401', '403', '404']},
                'SpecController.importDocument': {'operationId': 'importSpec',
                                                  'tags': ['specs'],
                                                  'summary': '导入 OpenAPI 规格',
                                                  'description': '首次导入省略 `specId`；再次导入传入已有 `specId` 以覆盖该规格草稿。\n'
                                                                 '解析失败整次拒绝且不写入半份数据；成功导入只改草稿，不影响已发布副本。\n',
                                                  'success_description': '导入结果与生成的草稿分组',
                                                  'errors': [['400', 'SpecRejected'], '401', '403', '404']},
                'SpecController.preview': {'operationId': 'previewSpec',
                                           'tags': ['specs'],
                                           'summary': '解析预览 OpenAPI 规格',
                                           'description': '只解析并返回标题与操作列表，不写库。',
                                           'success_description': '解析结果',
                                           'errors': [['400', 'SpecRejected'], '401', '403', '404']},
                'AttachmentController.upload': {'operationId': 'uploadAttachment',
                                                'tags': ['attachments'],
                                                'summary': '上传附件',
                                                'description': '仅编辑者与项目管理员可调用；上传后返回站内读取地址。',
                                                'multipart': {'required': ['file'],
                                                              'properties': {'file': {'description': '附件文件'}}},
                                                'success_description': '上传成功',
                                                'errors': ['400', '401', '403', '404']},
                'AttachmentController.download': {'operationId': 'downloadAttachment',
                                                  'tags': ['attachments'],
                                                  'summary': '读取附件',
                                                  'description': '按 Host 分流：工作区主机需要有效会话并校验组织成员身份；\n'
                                                                 '门户主机匿名可读，仅当附件被该门户已发布且公开的内容引用，否则返回 404。\n',
                                                  'success_description': '附件字节流',
                                                  'success_headers': {'Content-Disposition': {'description': '安全编码的 '
                                                                                                             'inline '
                                                                                                             '文件名',
                                                                                              'schema': {'type': 'string'}},
                                                                      'X-Content-Type-Options': {'schema': {'type': 'string',
                                                                                                            'example': 'nosniff'}},
                                                                      'Content-Security-Policy': {'schema': {'type': 'string',
                                                                                                             'example': 'sandbox; '
                                                                                                                        'default-src '
                                                                                                                        "'none'"}}},
                                                  'errors': ['401', '404']},
                'PortalController.home': {'operationId': 'getPortalHome',
                                          'tags': ['portal'],
                                          'summary': '门户首页',
                                          'description': '仅门户主机可读；返回当前可见版本的导航与首页内容。未指定版本或不存在时整体返回 404。',
                                          'success_description': '门户文档',
                                          'errors': ['404']},
                'PortalController.page': {'operationId': 'getPortalPage',
                                          'tags': ['portal'],
                                          'summary': '门户页面',
                                          'description': '仅门户主机可读；只渲染已发布且公开的节点，内部、草稿、其他组织与未知地址统一返回 404。',
                                          'success_description': '门户页面或 API 分组文档',
                                          'errors': ['404']},
                'SearchController.portal': {'operationId': 'searchPortal',
                                            'tags': ['portal', 'search'],
                                            'summary': '门户搜索',
                                            'description': '仅门户主机可读；限当前项目、当前可见版本中已发布且公开的正文与 API 操作。',
                                            'success_description': '门户搜索结果',
                                            'errors': ['404']}},
 'schemas': {'Error': {'manual': {'type': 'object',
                                  'required': ['error'],
                                  'properties': {'error': {'type': 'string',
                                                           'enum': ['invalid',
                                                                    'unauthorized',
                                                                    'forbidden',
                                                                    'not_found',
                                                                    'conflict',
                                                                    'error']},
                                                 'message': {'type': 'string'}}}},
             'SpecRejection': {'manual': {'type': 'object',
                                          'required': ['error', 'message', 'errors'],
                                          'properties': {'error': {'type': 'string', 'enum': ['invalid']},
                                                         'message': {'type': 'string', 'example': '这份 OpenAPI 无法解析'},
                                                         'errors': {'type': 'array', 'items': {'type': 'string'}}}}},
             'HealthResponse': {'required': ['status'], 'properties': {'status': {'enum': ['ok']}}},
             'SurfaceResponse': {'manual': {'type': 'object',
                                            'required': ['surface'],
                                            'properties': {'surface': {'type': 'string',
                                                                       'enum': ['workspace', 'portal']}}}},
             'OrgRole': {'manual': {'type': 'string', 'enum': ['owner', 'org_admin', 'member']}},
             'ProjectRole': {'manual': {'type': 'string', 'enum': ['project_admin', 'editor', 'reader']}},
             'Visibility': {'manual': {'type': 'string', 'enum': ['internal', 'public']}},
             'OrganizationView': {'required': ['id', 'name', 'role'],
                                  'properties': {'id': {'format': 'uuid'}, 'role': {'$ref': 'OrgRole'}}},
             'RegisterRequest': {'required': ['email', 'password', 'displayName'],
                                 'properties': {'email': {'format': 'email', 'maxLength': 200},
                                                'password': {'format': 'password', 'minLength': 8, 'maxLength': 72},
                                                'displayName': {'maxLength': 80},
                                                'organizationName': {'maxLength': 80,
                                                                     'description': '未提供 `invitationId` 时必填'},
                                                'invitationId': {'format': 'uuid',
                                                                 'nullable': True,
                                                                 'description': '提供时接受邀请加入已有组织'}}},
             'LoginRequest': {'required': ['email', 'password'],
                              'properties': {'email': {'format': 'email'}, 'password': {'format': 'password'}}},
             'SessionView': {'required': ['email',
                                          'displayName',
                                          'organizationId',
                                          'organizationName',
                                          'orgRole',
                                          'organizations'],
                             'properties': {'email': {'format': 'email'},
                                            'organizationId': {'format': 'uuid'},
                                            'orgRole': {'$ref': 'OrgRole'}}},
             'SwitchRequest': {'required': ['organizationId'], 'properties': {'organizationId': {'format': 'uuid'}}},
             'MemberSummary': {'required': ['userId', 'email', 'displayName', 'orgRole'],
                               'properties': {'email': {'format': 'email'},
                                              'orgRole': {'$ref': 'OrgRole'},
                                              'projectRole': {'$ref': 'ProjectRole',
                                                              'nullable': True,
                                                              'description': '在本项目的角色；未加入项目时为 null'}}},
             'InviteRequest': {'required': ['email'], 'properties': {'email': {'format': 'email'}}},
             'InvitationResult': {'required': ['id', 'email', 'joined'],
                                  'properties': {'email': {'format': 'email'},
                                                 'joined': {'description': '已有账号并直接加入组织时为 true'}}},
             'InvitationPreview': {'required': ['id', 'email', 'organizationName'],
                                   'properties': {'email': {'format': 'email'}}},
             'UserRequest': {'required': ['userId'], 'properties': {'userId': {'format': 'uuid'}}},
             'RoleRequest': {'required': ['role'], 'properties': {'role': {'$ref': 'ProjectRole'}}},
             'ProjectSummary': {'required': ['id', 'displayName', 'hostLabel', 'role'],
                                'properties': {'hostLabel': {'example': 'docs'},
                                               'role': {'$ref': 'ProjectRole'},
                                               'latestVersionLabel': {'nullable': True, 'example': 'v1'}}},
             'CreateProject': {'required': ['name', 'hostLabel'],
                               'properties': {'name': {'maxLength': 80},
                                              'hostLabel': {'pattern': '^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$',
                                                            'example': 'docs'}}},
             'ProjectDetail': {'required': ['id', 'displayName', 'hostLabel', 'role', 'versions'],
                               'properties': {'role': {'$ref': 'ProjectRole'},
                                              'primaryColor': {'nullable': True, 'example': '#4f46e5'},
                                              'logoAttachmentId': {'nullable': True}}},
             'VersionState': {'required': ['id', 'label', 'published', 'latest'],
                              'properties': {'label': {'example': 'v1'}, 'publishedAt': {'nullable': True}}},
             'CreateVersion': {'required': ['label'],
                               'properties': {'label': {'pattern': '^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$',
                                                        'example': 'v1'}}},
             'LatestRequest': {'required': ['versionId'], 'properties': {'versionId': {'format': 'uuid'}}},
             'NavPolicyRequest': {'required': ['policy'], 'properties': {'policy': {'enum': ['by_tag', 'whole_spec']}}},
             'PortalRequest': {'required': ['displayName'],
                               'properties': {'displayName': {'maxLength': 80},
                                              'logoAttachmentId': {'format': 'uuid', 'nullable': True},
                                              'primaryColor': {'nullable': True,
                                                               'pattern': '^#[0-9A-Fa-f]{6}$',
                                                               'example': '#4f46e5'}}},
             'PortalConfig': {'required': ['displayName'],
                              'properties': {'logoAttachmentId': {'nullable': True},
                                             'primaryColor': {'nullable': True}}},
             'PageRequest': {'required': ['title', 'slug'],
                             'properties': {'title': {'maxLength': 200},
                                            'slug': {'maxLength': 80, 'pattern': '^[a-z0-9]+(?:-[a-z0-9]+)*$'},
                                            'body': {'maxLength': 200000, 'description': 'Markdown 正文，缺省为空字符串'}}},
             'DraftPage': {'required': ['nodeId', 'title', 'slug', 'body', 'sort', 'visibility', 'published'],
                           'properties': {'visibility': {'$ref': 'Visibility'}, 'authorName': {'nullable': True}}},
             'PageItem': {'required': ['nodeId', 'title', 'slug', 'body', 'visibility', 'published'],
                          'properties': {'visibility': {'$ref': 'Visibility'}, 'authorName': {'nullable': True}}},
             'GroupItem': {'required': ['nodeId', 'title', 'slug', 'visibility', 'published'],
                           'properties': {'visibility': {'$ref': 'Visibility'}}},
             'VersionPages': {'required': ['id', 'label', 'published', 'latest', 'access', 'pages', 'groups'],
                              'properties': {'access': {'enum': ['draft', 'published']}}},
             'VisibilityRequest': {'required': ['visibility'], 'properties': {'visibility': {'$ref': 'Visibility'}}},
             'LinkTargets': {'required': ['pages', 'operations'],
                             'properties': {'pages': {'description': 'slug 到页面标题的映射'},
                                            'operations': {'description': 'specId/method/path 到操作标题的映射'}}},
             'ParsedOperation': {'required': ['method', 'path', 'tags'],
                                 'properties': {'method': {'enum': ['GET',
                                                                    'POST',
                                                                    'PUT',
                                                                    'PATCH',
                                                                    'DELETE',
                                                                    'OPTIONS',
                                                                    'HEAD',
                                                                    'TRACE']},
                                                'operationId': {'nullable': True},
                                                'summary': {'nullable': True},
                                                'description': {'nullable': True}}},
             'ParsedSpec': {'required': ['label', 'operations'],
                            'properties': {'label': {'description': '来自 OpenAPI info.title'}}},
             'SpecImportRequest': {'required': ['document'],
                                   'properties': {'document': {'maxLength': 1000000,
                                                               'description': 'OpenAPI 3 文档正文（JSON 或 YAML）'},
                                                  'specId': {'format': 'uuid',
                                                             'nullable': True,
                                                             'description': '提供时覆盖已有规格草稿，省略时新建规格'}}},
             'SpecGroup': {'required': ['nodeId', 'title', 'slug'],
                           'properties': {'tag': {'nullable': True, 'description': '未分组为空串，整份规格一组时为 null'}}},
             'ImportedSpec': {'required': ['specId', 'label', 'operationCount', 'groups']},
             'SpecSummary': {'required': ['specId', 'label', 'operationCount']},
             'PageHit': {'required': ['nodeId',
                                      'title',
                                      'slug',
                                      'versionId',
                                      'versionLabel',
                                      'snippet',
                                      'source',
                                      'url'],
                         'properties': {'source': {'enum': ['draft', 'published']}}},
             'OperationHit': {'required': ['specId',
                                           'method',
                                           'path',
                                           'groupNodeId',
                                           'groupTitle',
                                           'groupSlug',
                                           'versionId',
                                           'versionLabel',
                                           'snippet',
                                           'source',
                                           'url'],
                              'properties': {'operationId': {'nullable': True},
                                             'summary': {'nullable': True},
                                             'source': {'enum': ['draft', 'published']}}},
             'SearchResults': {'required': ['pages', 'operations', 'truncated']},
             'PortalSearch': {'required': ['version', 'results'],
                              'properties': {'version': {'description': '解析后的版本标签，不是客户端原样参数'}}},
             'PortalNavItem': {'required': ['title', 'slug']},
             'PortalPage': {'required': ['title', 'slug', 'body']},
             'PortalOperation': {'required': ['method', 'path', 'tags', 'anchor'],
                                 'properties': {'operationId': {'nullable': True},
                                                'summary': {'nullable': True},
                                                'description': {'nullable': True}}},
             'PortalGroup': {'required': ['title', 'slug', 'operations']},
             'PortalDocument': {'required': ['displayName', 'version', 'versions', 'nav', 'linkTargets'],
                                'properties': {'primaryColor': {'nullable': True},
                                               'logoUrl': {'nullable': True},
                                               'page': {'$ref': 'PortalPage', 'nullable': True},
                                               'group': {'$ref': 'PortalGroup', 'nullable': True}}},
             'UploadedAttachment': {'required': ['id', 'url'],
                                    'properties': {'id': {'format': 'uuid'},
                                                   'url': {'example': '/api/attachments/0f1e2d3c-4b5a-6978-8c9d-0e1f2a3b4c5d'}}}}}
META["schemas"]["OrganizationSummary"] = {
    "required": ["id", "name", "role"],
    "properties": {"role": {"$ref": "OrgRole"}},
}
META["schemas"].update(
    {
        "OperationParameter": {
            "required": ["name", "in", "required", "type"],
            "properties": {"description": {"nullable": True}},
        },
        "OperationField": {
            "required": ["name", "type", "required"],
            "properties": {"description": {"nullable": True}},
        },
        "OperationContent": {
            "required": ["mediaType", "schemaType", "fields"],
            "properties": {"example": {"nullable": True}},
        },
        "OperationRequestBody": {
            "required": ["required", "contents"],
            "properties": {"description": {"nullable": True}},
        },
        "OperationResponse": {
            "required": ["status", "contents"],
            "properties": {"description": {"nullable": True}},
        },
        "OperationDetails": {
            "required": ["parameters", "requestBody", "responses"],
            "properties": {"requestBody": {"$ref": "OperationRequestBody", "nullable": True}},
        },
    }
)
META["schemas"]["ParsedOperation"]["required"] = ["method", "path", "tags", "details"]
META["schemas"]["PortalOperation"]["required"] = [
    "method",
    "path",
    "tags",
    "anchor",
    "parameters",
    "requestBody",
    "responses",
]
META["schemas"]["PortalOperation"]["properties"]["requestBody"] = {
    "$ref": "OperationRequestBody",
    "nullable": True,
}

# ---------------------------------------------------------------------------
# Java 源码解析
# ---------------------------------------------------------------------------


def mask_java(text: str) -> str:
    """把注释与字符串/字符字面量替换成等长空格，便于按结构做括号匹配。"""
    out = list(text)
    i = 0
    size = len(text)
    while i < size:
        if text.startswith("//", i):
            end = text.find("\n", i)
            end = size if end == -1 else end
            for k in range(i, end):
                out[k] = " "
            i = end
        elif text.startswith("/*", i):
            end = text.find("*/", i + 2)
            end = size if end == -1 else end + 2
            for k in range(i, end):
                if out[k] != "\n":
                    out[k] = " "
            i = end
        elif text[i] == '"':
            start = i
            j = i + 1
            while j < size:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    j += 1
                    break
                j += 1
            for k in range(start, min(j, size)):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif text[i] == "'":
            start = i
            j = i + 1
            while j < size:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == "'":
                    j += 1
                    break
                j += 1
            for k in range(start, min(j, size)):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        else:
            i += 1
    return "".join(out)


def find_matching(text: str, start: int, open_char: str, close_char: str) -> int:
    depth = 0
    i = start
    size = len(text)
    in_string = False
    while i < size:
        ch = text[i]
        if in_string:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_string = False
        elif ch == '"':
            in_string = True
        elif ch == open_char:
            depth += 1
        elif ch == close_char:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    raise ValueError(f"找不到配对的 {open_char}{close_char}")


def split_top_level(text: str, separator: str = ",") -> list[str]:
    parts: list[str] = []
    start = 0
    depth_angle = 0
    depth_paren = 0
    depth_bracket = 0
    in_string = False
    in_char = False
    i = 0
    size = len(text)
    while i < size:
        ch = text[i]
        if in_string:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_string = False
        elif in_char:
            if ch == "\\":
                i += 2
                continue
            if ch == "'":
                in_char = False
        elif ch == '"':
            in_string = True
        elif ch == "'":
            in_char = True
        elif ch == "<":
            depth_angle += 1
        elif ch == ">":
            depth_angle = max(0, depth_angle - 1)
        elif ch == "(":
            depth_paren += 1
        elif ch == ")":
            depth_paren -= 1
        elif ch == "[":
            depth_bracket += 1
        elif ch == "]":
            depth_bracket -= 1
        elif (
            ch == separator
            and depth_angle == 0
            and depth_paren == 0
            and depth_bracket == 0
        ):
            parts.append(text[start:i])
            start = i + 1
        i += 1
    parts.append(text[start:])
    return [part for part in parts if part.strip()]


def parse_declaration(text: str) -> tuple[str, str, list[tuple[str, str]]]:
    """解析 `@Ann(...) Type name`，返回 (type, name, annotations)。"""
    work = text.strip()
    annotations: list[tuple[str, str]] = []
    while work.startswith("@"):
        match = re.match(r"@([\w.]+)\s*", work)
        if not match:
            break
        name = match.group(1).split(".")[-1]
        rest = work[match.end() :]
        args = ""
        if rest.startswith("("):
            close = find_matching(rest, 0, "(", ")")
            args = rest[1:close]
            rest = rest[close + 1 :]
        annotations.append((name, args))
        work = rest.strip()
    work = re.sub(r"^final\s+", "", work)
    match = re.search(r"([A-Za-z_$][\w$]*)\s*$", work)
    if not match:
        raise ValueError(f"无法解析 Java 声明: {text!r}")
    name = match.group(1)
    java_type = work[: match.start(1)].strip()
    return java_type, name, annotations


def annotation_attr(args: str, *names: str) -> str | None:
    for name in names:
        match = re.search(rf"\b{name}\s*=\s*\"([^\"]*)\"", args)
        if match:
            return match.group(1)
    return None


def annotation_required(args: str, default: bool) -> bool:
    match = re.search(r"\brequired\s*=\s*(true|false)", args)
    return default if not match else match.group(1) == "true"


def normalize_type(java_type: str) -> str:
    return re.sub(r"\s+", " ", java_type.strip())


def split_generic(java_type: str) -> tuple[str, list[str]]:
    text = normalize_type(java_type)
    if not text.endswith(">"):
        return text, []
    open_idx = text.find("<")
    if open_idx == -1:
        return text, []
    base = text[:open_idx].strip()
    inner = text[open_idx + 1 : -1]
    return base, [part.strip() for part in split_top_level(inner, ",")]


def simple_type_name(java_type: str) -> str:
    return normalize_type(java_type).split(".")[-1]


def parse_controller_file(file_path: Path) -> list[dict]:
    raw = file_path.read_text(encoding="utf-8")
    masked = mask_java(raw)
    class_name = file_path.stem
    operations: list[dict] = []
    for match in re.finditer(r"@(Get|Post|Put|Delete|Patch)Mapping\b", masked):
        annotation_name = match.group(1)
        http_method = annotation_name.upper()
        pos = match.end()
        while pos < len(masked) and masked[pos].isspace():
            pos += 1
        args_raw = ""
        if pos < len(masked) and masked[pos] == "(":
            close = find_matching(masked, pos, "(", ")")
            args_raw = raw[pos + 1 : close]
            pos = close + 1
        # 去掉 annotation 剩余空白后定位方法体左花括号
        body_open = masked.find("{", pos)
        if body_open == -1:
            raise ValueError(f"{file_path.name}: 找不到方法体")
        header_raw = raw[pos:body_open]
        header_masked = masked[pos:body_open]
        paren_idx = header_masked.find("(")
        if paren_idx == -1:
            raise ValueError(f"{file_path.name}: 无法解析方法签名 {header_raw!r}")
        before = header_masked[:paren_idx]
        method_match = re.search(r"([A-Za-z_$][\w$]*)\s*$", before)
        if not method_match:
            raise ValueError(f"{file_path.name}: 无法解析方法名 {header_raw!r}")
        method_name = method_match.group(1)
        return_type_raw = header_raw[: method_match.start(1)]
        return_type_raw = re.sub(
            r"^\s*(?:(?:public|private|protected|static|final|abstract|synchronized|native|strictfp|default)\s+)*",
            "",
            return_type_raw,
        ).strip()
        return_type = normalize_type(return_type_raw)
        params_close = find_matching(masked, pos + paren_idx, "(", ")")
        params_raw = raw[pos + paren_idx + 1 : params_close]
        body_close = find_matching(masked, body_open, "{", "}")
        body_masked = masked[body_open + 1 : body_close]

        literal_path = re.search(r'"([^"]+)"', args_raw)
        route_path = annotation_attr(args_raw, "path", "value") or (
            literal_path.group(1) if literal_path else ""
        )
        if not route_path:
            raise ValueError(f"{file_path.name}: @{annotation_name}Mapping 缺少路径")
        consumes = (
            "multipart/form-data"
            if "MULTIPART_FORM_DATA" in args_raw or "multipart/form-data" in args_raw
            else "application/json"
        )

        parameters: list[dict] = []
        request_body_type: str | None = None
        request_parts: list[dict] = []
        for raw_param in split_top_level(params_raw, ","):
            java_type, param_name, annotations = parse_declaration(raw_param)
            ann_map = {name: args for name, args in annotations}
            simple = simple_type_name(java_type)
            if simple in {"HttpServletRequest", "HttpServletResponse"}:
                continue
            if "PathVariable" in ann_map:
                args = ann_map["PathVariable"]
                name = annotation_attr(args, "value", "name") or param_name
                parameters.append(
                    {
                        "kind": "path",
                        "name": name,
                        "java_type": java_type,
                        "required": True,
                    }
                )
            elif "RequestParam" in ann_map:
                args = ann_map["RequestParam"]
                name = annotation_attr(args, "value", "name") or param_name
                parameters.append(
                    {
                        "kind": "query",
                        "name": name,
                        "java_type": java_type,
                        "required": annotation_required(args, True),
                    }
                )
            elif "RequestPart" in ann_map:
                args = ann_map["RequestPart"]
                name = annotation_attr(args, "value", "name") or param_name
                request_parts.append(
                    {
                        "name": name,
                        "java_type": java_type,
                        "required": annotation_required(args, True),
                    }
                )
            elif "RequestBody" in ann_map:
                request_body_type = java_type
            else:
                raise ValueError(
                    f"{file_path.name}.{method_name}: 未识别的参数 {param_name} ({java_type})"
                )

        secure = bool(
            re.search(r"\b(?:current|requireSession)\s*\(\s*request\s*\)", body_masked)
            or "SessionCookies.read(request)" in body_masked
        )
        operations.append(
            {
                "key": f"{class_name}.{method_name}",
                "controller": class_name,
                "method_name": method_name,
                "http_method": http_method,
                "path": route_path,
                "consumes": consumes,
                "parameters": parameters,
                "request_body_type": request_body_type,
                "request_parts": request_parts,
                "return_type": return_type,
                "secure": secure,
            }
        )
    return operations


def parse_controllers() -> list[dict]:
    operations: list[dict] = []
    files = sorted((SERVER_DIR / "faircopy" / "server").glob("*Controller.java"))
    for file in files:
        operations.extend(parse_controller_file(file))
    if not operations:
        raise SystemExit("未找到任何 Controller 路由")
    return operations


def parse_records() -> dict[str, list[tuple[str, str]]]:
    files = sorted((SERVER_DIR).rglob("*.java"))
    files += sorted((MODULES_DIR).glob("*/src/main/java/**/*.java"))
    records: dict[str, list[tuple[str, str]]] = {}
    duplicates: set[str] = set()
    for file in files:
        raw = file.read_text(encoding="utf-8")
        masked = mask_java(raw)
        for match in re.finditer(
            r"\brecord\s+([A-Za-z_$][\w$]*)\s*(?:<[^>]*>\s*)?\(", masked
        ):
            name = match.group(1)
            open_paren = match.end() - 1
            close_paren = find_matching(masked, open_paren, "(", ")")
            header = raw[open_paren + 1 : close_paren]
            fields: list[tuple[str, str]] = []
            for part in split_top_level(header, ","):
                java_type, field_name, _ = parse_declaration(part)
                fields.append((field_name, normalize_type(java_type)))
            if name in records and records[name] != fields:
                duplicates.add(name)
            else:
                records[name] = fields
    for name in duplicates:
        records.pop(name, None)
    return records


# ---------------------------------------------------------------------------
# 生成 OpenAPI 文档
# ---------------------------------------------------------------------------


class SpecBuilder:
    def __init__(self, meta: dict, records: dict[str, list[tuple[str, str]]]):
        self.meta = meta
        self.records = records
        self.schemas: dict[str, dict] = {}
        self.pending_schemas: list[str] = []
        self.path_parameters: dict[str, dict] = {}
        self.used_parameters: list[str] = []
        self.operation_ids: set[str] = set()
        self.missing_meta: list[str] = []

    def schema_for_type(self, java_type: str) -> dict:
        text = normalize_type(java_type)
        base, generics = split_generic(text)
        base = simple_type_name(base)
        if base == "List" or base == "Set" or base == "Collection":
            if len(generics) != 1:
                raise ValueError(f"无法解析集合类型: {java_type}")
            return {"type": "array", "items": self.schema_for_type(generics[0])}
        if base == "Map":
            if len(generics) != 2:
                raise ValueError(f"无法解析 Map 类型: {java_type}")
            return {
                "type": "object",
                "additionalProperties": self.schema_for_type(generics[1]),
            }
        if base == "MultipartFile":
            return {"type": "string", "format": "binary"}
        if base in SCALAR_TYPES:
            return copy.deepcopy(SCALAR_TYPES[base])
        if base in self.records or self.is_manual_schema(base):
            self.register_schema(base)
            return {"$ref": f"#/components/schemas/{base}"}
        raise ValueError(f"无法为 Java 类型生成 Schema: {java_type}")

    def is_manual_schema(self, name: str) -> bool:
        entry = self.meta.get("schemas", {}).get(name)
        return isinstance(entry, dict) and "manual" in entry

    def register_schema(self, name: str) -> None:
        if name in self.schemas or name in self.pending_schemas:
            return
        self.pending_schemas.append(name)

    def build_schemas(self) -> dict:
        schemas_meta = self.meta.get("schemas", {})
        # 先放置元数据里的手工 Schema，保持稳定顺序
        for name, entry in schemas_meta.items():
            if isinstance(entry, dict) and "manual" in entry:
                self.schemas[name] = copy.deepcopy(entry["manual"])
        # 再构建所有被引用到的、由 Java record 推导的 Schema
        while self.pending_schemas:
            name = self.pending_schemas.pop(0)
            if name in self.schemas:
                continue
            if name not in self.records:
                entry = schemas_meta.get(name)
                if isinstance(entry, dict) and "manual" in entry:
                    self.schemas[name] = copy.deepcopy(entry["manual"])
                    continue
                raise ValueError(f"找不到 record 定义: {name}")
            self.schemas[name] = self.build_record_schema(name)
        # 手工 Schema 可能引用其他 schema（目前用 $ref 字符串手动写），补齐引用
        return self.schemas

    def build_record_schema(self, name: str) -> dict:
        entry = self.meta.get("schemas", {}).get(name, {})
        schema: dict = {"type": "object"}
        required = entry.get("required")
        if required:
            schema["required"] = list(required)
        properties: dict[str, dict] = {}
        prop_meta = entry.get("properties", {})
        for field_name, java_type in self.records[name]:
            base = self.schema_for_type(java_type)
            override = prop_meta.get(field_name, {})
            properties[field_name] = apply_property_override(base, override)
        schema["properties"] = properties
        for key in ("description",):
            if key in entry:
                schema[key] = entry[key]
        return schema

    def build_parameters_components(self) -> dict:
        meta = self.meta.get("parameters", {})
        result: dict[str, dict] = {}
        for name in self.used_parameters:
            entry = meta.get(name, {})
            info = self.path_parameters[name]
            schema = self.schema_for_type(info["java_type"])
            if "schema" in entry:
                schema = copy.deepcopy(entry["schema"])
            parameter = {
                "name": name,
                "in": "path",
                "required": True,
                "description": entry.get("description", ""),
                "schema": schema,
            }
            result[name] = parameter
        return result

    def build_operation(self, operation: dict) -> dict:
        key = operation["key"]
        op_meta = self.meta.get("operations", {}).get(key)
        if op_meta is None:
            self.missing_meta.append(key)
            op_meta = {}

        operation_id = op_meta.get("operationId")
        if not operation_id:
            candidate = operation["method_name"]
            if candidate in self.operation_ids:
                prefix = operation["controller"].removesuffix("Controller").lower()
                candidate = prefix + candidate[:1].upper() + candidate[1:]
            suffix = 2
            base_candidate = candidate
            while candidate in self.operation_ids:
                candidate = f"{base_candidate}{suffix}"
                suffix += 1
            operation_id = candidate
        self.operation_ids.add(operation_id)

        if "tags" in op_meta:
            tags = list(op_meta["tags"])
        else:
            controller_tags = self.meta.get("controller_tags", {})
            default_tag = controller_tags.get(operation["controller"])
            if default_tag:
                tags = [default_tag]
            else:
                tags = [operation["controller"].removesuffix("Controller").lower()]

        result: dict = {}
        if tags:
            result["tags"] = tags
        result["operationId"] = operation_id
        result["summary"] = op_meta.get("summary", operation["method_name"])
        if op_meta.get("description"):
            result["description"] = op_meta["description"]

        if not operation["secure"]:
            result["security"] = []

        servers = self.servers_for_operation(operation, op_meta)
        if servers is not None:
            result["servers"] = servers

        parameters: list[dict] = []
        query_meta_all = self.meta.get("query_parameters", {})
        for parameter in operation["parameters"]:
            if parameter["kind"] == "path":
                name = parameter["name"]
                self.path_parameters.setdefault(name, parameter)
                if name not in self.used_parameters:
                    self.used_parameters.append(name)
                parameters.append({"$ref": f"#/components/parameters/{name}"})
            else:
                name = parameter["name"]
                meta = query_meta_all.get(name, {})
                schema = self.schema_for_type(parameter["java_type"])
                if "schema" in meta:
                    schema = copy.deepcopy(meta["schema"])
                if "example" in meta:
                    schema["example"] = meta["example"]
                query_param = {
                    "name": name,
                    "in": "query",
                    "required": bool(meta.get("required", parameter["required"])),
                    "description": meta.get("description", ""),
                    "schema": schema,
                }
                parameters.append(query_param)
        if parameters:
            result["parameters"] = parameters

        # 请求体
        if operation["request_parts"]:
            content_schema, body_meta = self.multipart_schema(operation, op_meta)
            result["requestBody"] = {
                "required": body_meta.get("required_flag", True) if isinstance(body_meta, dict) else True,
                "content": {
                    "multipart/form-data": {
                        "schema": content_schema,
                    }
                },
            }
        elif operation["request_body_type"]:
            schema_name = op_meta.get("request_schema")
            if schema_name:
                schema = {"$ref": f"#/components/schemas/{schema_name}"}
                self.register_schema(schema_name)
            else:
                schema = self.schema_for_type(operation["request_body_type"])
            content: dict = {"schema": schema}
            if "request_example" in op_meta:
                content["example"] = copy.deepcopy(op_meta["request_example"])
            result["requestBody"] = {
                "required": True,
                "content": {"application/json": content},
            }
        elif op_meta.get("request_body"):
            result["requestBody"] = copy.deepcopy(op_meta["request_body"])

        # 成功响应
        return_type = operation["return_type"]
        base_return, return_generics = split_generic(return_type)
        base_return = simple_type_name(base_return)
        success_status = "200"
        if base_return == "ResponseEntity":
            inner = return_generics[0] if return_generics else "Void"
            inner_base = simple_type_name(split_generic(inner)[0])
            if inner_base == "Void":
                success_status = "204"
                success: dict = {"description": op_meta.get("success_description", "成功")}
            elif inner_base == "InputStreamResource":
                success_status = op_meta.get("success_status", "200")
                success = self.binary_success(operation, op_meta)
            else:
                success = self.json_success(operation, op_meta, inner)
        else:
            success = self.json_success(operation, op_meta, return_type)
        response_status = op_meta.get("success_status", success_status)
        responses: dict = {response_status: success}

        standard_responses = self.meta.get("responses", {})
        default_errors = (
            [("400", "BadRequest"), ("401", "Unauthorized"), ("403", "Forbidden"), ("404", "NotFound")]
            if operation["secure"]
            else [("400", "BadRequest"), ("404", "NotFound")]
        )
        errors = op_meta.get("errors")
        if errors is None:
            error_entries = default_errors
        else:
            error_entries = []
            for error in errors:
                if isinstance(error, str):
                    error_entries.append((error, default_response_name(error)))
                else:
                    error_entries.append((error[0], error[1]))
        for status, component in error_entries:
            responses[status] = {"$ref": f"#/components/responses/{component}"}
        result["responses"] = responses
        return result

    def multipart_schema(self, operation: dict, op_meta: dict) -> tuple[dict, dict]:
        body_meta = op_meta.get("multipart", {})
        properties: dict[str, dict] = {}
        required: list[str] = []
        for part in operation["request_parts"]:
            schema = self.schema_for_type(part["java_type"])
            override = body_meta.get("properties", {}).get(part["name"], {})
            properties[part["name"]] = apply_property_override(schema, override)
            if override.get("required") or part["required"]:
                required.append(part["name"])
        for name in body_meta.get("required", []):
            if name not in required:
                required.append(name)
        schema: dict = {"type": "object"}
        if required:
            schema["required"] = required
        schema["properties"] = properties
        return schema, body_meta

    def json_success(self, operation: dict, op_meta: dict, return_type: str) -> dict:
        schema_name = op_meta.get("success_schema")
        if schema_name:
            self.register_schema(schema_name)
            schema = {"$ref": f"#/components/schemas/{schema_name}"}
        else:
            schema = self.schema_for_type(return_type)
        content: dict = {"schema": schema}
        if "success_example" in op_meta:
            content["example"] = copy.deepcopy(op_meta["success_example"])
        success: dict = {"description": op_meta.get("success_description", "成功")}
        if op_meta.get("success_headers"):
            success["headers"] = copy.deepcopy(op_meta["success_headers"])
        success["content"] = {"application/json": content}
        return success

    def binary_success(self, operation: dict, op_meta: dict) -> dict:
        success: dict = {"description": op_meta.get("success_description", "成功")}
        if op_meta.get("success_headers"):
            success["headers"] = copy.deepcopy(op_meta["success_headers"])
        success["content"] = {
            "application/octet-stream": {
                "schema": {"type": "string", "format": "binary"}
            }
        }
        return success

    def servers_for_operation(self, operation: dict, op_meta: dict) -> list[dict] | None:
        if "servers" in op_meta:
            return copy.deepcopy(op_meta["servers"])
        if operation["key"] == "AttachmentController.download":
            return copy.deepcopy(self.meta["servers"]["attachment_download"])
        if operation["controller"] == "PortalController" or (
            operation["controller"] == "SearchController" and operation["method_name"] == "portal"
        ):
            return copy.deepcopy(self.meta["servers"]["portal"])
        return None

    def build_paths(self, operations: list[dict]) -> dict:
        paths: dict[str, dict] = {}
        for operation in operations:
            path_item = paths.setdefault(operation["path"], {})
            method_key = operation["http_method"].lower()
            if method_key in path_item:
                raise ValueError(f"重复路由: {operation['http_method']} {operation['path']}")
            path_item[method_key] = self.build_operation(operation)
        return paths

    def build(self, operations: list[dict]) -> dict:
        paths = self.build_paths(operations)
        schemas = self.build_schemas()
        parameters = self.build_parameters_components()
        document: dict = {
            "openapi": "3.0.3",
            "info": copy.deepcopy(self.meta["info"]),
            "servers": copy.deepcopy(self.meta["servers"]["workspace_only"]),
            "tags": copy.deepcopy(self.meta["tags"]),
            "security": [{"cookieAuth": []}],
            "paths": paths,
            "components": {
                "securitySchemes": copy.deepcopy(self.meta["security_schemes"]),
                "parameters": parameters,
                "responses": copy.deepcopy(self.meta["responses"]),
                "schemas": schemas,
            },
        }
        validate_document(document)
        return document


def default_response_name(status: str) -> str:
    return {
        "400": "BadRequest",
        "401": "Unauthorized",
        "403": "Forbidden",
        "404": "NotFound",
        "409": "Conflict",
    }.get(status, "BadRequest")


def apply_property_override(base: dict, override: dict) -> dict:
    if not override:
        return base
    if "$ref" in override:
        ref = f"#/components/schemas/{override['$ref']}"
        rest = {k: copy.deepcopy(v) for k, v in override.items() if k not in {"$ref", "nullable"}}
        if override.get("nullable"):
            result: dict = {"nullable": True, "allOf": [{"$ref": ref}]}
            result.update(rest)
            return result
        result = {"$ref": ref}
        result.update(rest)
        return result
    result = copy.deepcopy(base)
    for key, value in override.items():
        result[key] = copy.deepcopy(value)
    return result


# ---------------------------------------------------------------------------
# 校验与输出
# ---------------------------------------------------------------------------


def collect_refs(value, refs: list[str]) -> None:
    if isinstance(value, dict):
        ref = value.get("$ref")
        if isinstance(ref, str):
            refs.append(ref)
        for child in value.values():
            collect_refs(child, refs)
    elif isinstance(value, list):
        for child in value:
            collect_refs(child, refs)


def resolve_pointer(document: dict, ref: str):
    if not ref.startswith("#/"):
        raise KeyError(ref)
    node = document
    for raw in ref[2:].split("/"):
        token = raw.replace("~1", "/").replace("~0", "~")
        if not isinstance(node, dict) or token not in node:
            raise KeyError(ref)
        node = node[token]
    return node


def validate_document(document: dict) -> None:
    version = document.get("openapi")
    if not isinstance(version, str) or not version.startswith("3."):
        raise SystemExit("openapi 字段必须声明 OpenAPI 3.x 版本")
    refs: list[str] = []
    collect_refs(document, refs)
    for ref in sorted(set(refs)):
        if not ref.startswith("#/"):
            raise SystemExit(f"不允许外部 $ref：{ref}")
        try:
            resolve_pointer(document, ref)
        except KeyError:
            raise SystemExit(f"$ref 无法解析：{ref}")

    operation_ids: set[str] = set()
    for path, item in document["paths"].items():
        if not isinstance(item, dict):
            continue
        placeholders = set(re.findall(r"\{([^}]+)\}", path))
        for method, operation in item.items():
            if method not in HTTP_METHODS or not isinstance(operation, dict):
                continue
            operation_id = operation.get("operationId")
            if not operation_id:
                raise SystemExit(f"{method.upper()} {path} 缺少 operationId")
            if operation_id in operation_ids:
                raise SystemExit(f"operationId 重复：{operation_id}")
            operation_ids.add(operation_id)
            names: set[str] = set()
            for parameter in operation.get("parameters", []):
                if "$ref" in parameter:
                    parameter = resolve_pointer(document, parameter["$ref"])
                if parameter.get("in") == "path":
                    names.add(parameter.get("name"))
            missing = placeholders - names
            if missing:
                raise SystemExit(
                    f"{method.upper()} {path} 缺少路径参数声明：{', '.join(sorted(missing))}"
                )


class LiteralStringDumper(yaml.SafeDumper):
    pass


def _represent_string(dumper, data):
    if "\n" in data:
        return dumper.represent_scalar("tag:yaml.org,2002:str", data, style="|")
    return dumper.represent_scalar("tag:yaml.org,2002:str", data)


LiteralStringDumper.add_representer(str, _represent_string)


def dump_yaml(document: dict) -> str:
    return yaml.dump(
        document,
        Dumper=LiteralStringDumper,
        allow_unicode=True,
        sort_keys=False,
        default_flow_style=False,
        width=4096,
    )


def dump_json(document: dict) -> str:
    return json.dumps(document, ensure_ascii=False, indent=2) + "\n"


def write_atomic(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temp_name = tempfile.mkstemp(dir=path.parent, prefix=path.name + ".", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            handle.write(content)
        os.chmod(temp_name, 0o644)
        os.replace(temp_name, path)
    except BaseException:
        try:
            os.unlink(temp_name)
        except FileNotFoundError:
            pass
        raise


def generate() -> dict:
    operations = parse_controllers()
    records = parse_records()
    builder = SpecBuilder(META, records)
    document = builder.build(operations)
    if builder.missing_meta:
        print(
            "提示：以下接口没有 META 展示信息，已使用默认生成：\n  "
            + "\n  ".join(builder.missing_meta),
            file=sys.stderr,
        )
    return document


def main() -> int:
    parser = argparse.ArgumentParser(description="根据 Java 源码生成 OpenAPI YAML 与 JSON")
    parser.add_argument("--check", action="store_true", help="只检查现有文件是否与源码一致")
    args = parser.parse_args()

    document = generate()
    yaml_content = dump_yaml(document)
    json_content = dump_json(document)

    if args.check:
        problems = []
        if not YAML_PATH.exists() or YAML_PATH.read_text(encoding="utf-8") != yaml_content:
            problems.append(f"{YAML_PATH.relative_to(ROOT)} 需要重新生成")
        if not JSON_PATH.exists() or JSON_PATH.read_text(encoding="utf-8") != json_content:
            problems.append(f"{JSON_PATH.relative_to(ROOT)} 需要重新生成")
        if problems:
            raise SystemExit("；".join(problems) + "，请运行 scripts/update-openapi.py")
        print(
            f"校验通过：{sum(len([m for m in item if m in HTTP_METHODS]) for item in document['paths'].values())} 个操作"
        )
        return 0

    write_atomic(YAML_PATH, yaml_content)
    write_atomic(JSON_PATH, json_content)
    operation_count = sum(
        len([method for method in item if method in HTTP_METHODS])
        for item in document["paths"].values()
    )
    print(
        f"已生成 {YAML_PATH.relative_to(ROOT)} 与 {JSON_PATH.relative_to(ROOT)}："
        f"{operation_count} 个操作，{len(document['components']['schemas'])} 个 Schema"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())