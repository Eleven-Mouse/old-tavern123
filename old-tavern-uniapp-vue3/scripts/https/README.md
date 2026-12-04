# 微信真机 HTTPS 联调

手机日志已经确认：`<wx-image>` 拒绝 HTTP 图片，要求升级 HTTPS。开启调试、关闭开发工具域名校验以及手机浏览器可以访问 HTTP 图片，都不能作为图片组件可以加载的验收结论。

`nginx.conf.example` 让 API 与图片共用一个 HTTPS 域名，保留原请求路径。Nginx 只代理 `/app-api/` 和只读文件路径 `/admin-api/infra/file/`，其他路径返回 404。

## 准备条件

1. 安装 Nginx；后端继续在本机 `48081` 端口运行。
2. 准备自己控制的真实域名和手机信任的证书，证书的域名必须与访问地址一致，并包含完整证书链。示例中的 `tavern-dev.example.com` 不能直接使用。
3. 手机必须能把该域名解析到运行 Nginx 的电脑，并能访问 TCP 443。局域网联调可以使用局域网 DNS；仅修改电脑 hosts 不会影响手机解析。域名证书可以通过 DNS 验证方式申请，无需因此把本机后端开放到公网。

当前没有安装 Nginx，也没有可用域名和证书。本目录只准备配置，不生成受信证书、不启动服务、不修改防火墙或 DNS。自签名证书不能默认视为手机或微信信任的证书。

## 配置与启动（Windows）

1. 复制 `nginx.conf.example` 到 Nginx 安装目录下的 `conf/tavern-dev.conf`。
2. 将配置里的域名和证书路径替换为真实值；若后端不在本机 `48081`，修改 `upstream tavern_backend`。
3. 将完整证书链与私钥放在配置指定位置。私钥放在仓库外，不要提交到 Git。
4. 在 Nginx 安装目录执行：

```powershell
.\nginx.exe -t -c conf/tavern-dev.conf
Start-Process -FilePath .\nginx.exe -ArgumentList '-c', 'conf/tavern-dev.conf' -WorkingDirectory (Get-Location).Path -WindowStyle Hidden
```

先确认 `nginx -t` 成功，再执行启动命令。后续修改配置后，仍先执行检查，再执行：

```powershell
.\nginx.exe -s reload -c conf/tavern-dev.conf
```

需要停止本次启动的 Nginx 时执行：

```powershell
.\nginx.exe -s quit -c conf/tavern-dev.conf
```

## 客户端统一配置

HTTPS 入口可用后，只修改 `config/index.js` 的 `DEV_SERVER_URL` 为实际 HTTPS 源地址，末尾不带 `/`，也不带 `/app-api`：

```js
const DEV_SERVER_URL = 'https://你的实际域名'
```

API、上传及历史文件图片地址均从该配置派生。正式环境使用 `PROD_SERVER_URL`。不要把现有 HTTP 端口直接改写成 HTTPS，也不要把示例域名写入正在使用的配置。

若数据库还包含其他旧图片服务器地址，在同一配置文件的 `FILE_URL_ORIGINS` 中补充原地址即可。第三方 CDN 图片继续使用其原地址。

发布前，在微信公众平台为实际域名配置对应的 `request`、`uploadFile`、`downloadFile` 服务器域名，并在关闭调试的手机上验证。

## 验收

- 手机浏览器访问实际 HTTPS 图片，能直接打开且没有证书错误；不要使用跳过证书验证的结果验收。
- `https://实际域名/app-api/ad/list?shop_id=0` 返回当前本地后端的广告数据。
- 重新编译并刷新手机预览，确认轮播图、商品图和商品详情大图出现。
- 手机日志中不再出现“图片链接不再支持 HTTP 协议”或证书错误。
- `/admin-api/system/user/page` 等后台路径经此入口返回 404。

当前未执行 Nginx 配置运行检查、证书信任检查及微信真机验收，完成上述前置条件后才能确认 HTTPS 联调可用。

参考：[Nginx HTTPS 配置](https://nginx.org/en/docs/http/configuring_https_servers.html)、[Nginx Windows 运行方式](https://nginx.org/en/docs/windows.html)。
