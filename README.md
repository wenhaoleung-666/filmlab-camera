# FILM LAB — Android native project (prototype 0.1.0)

为 vivo X200 Ultra 定制的美式复古胶片相机 Android 原生工程。

## 已实现代码
- CameraX 后置相机预览与高质量拍摄。
- 六组原创胶片预设：Portra 400、Gold 200、Fuji 400、Cine 800T、Ektar 100、Ilford HP5。
- 专业/复古两种色彩处理模式。
- 胶片颗粒强度滑杆，默认 65%。
- 14/35/85mm 视角入口（通过 zoom ratio 请求；是否切换到 vivo 对应物理镜头取决于厂商 Camera2 HAL，需真机验证）。
- 保存到 Pictures/FILM LAB；本地处理，不上传照片。

## 无电脑云端编译
项目已附带 GitHub Actions 工作流 `.github/workflows/android-apk.yml`。用手机将解压后的**全部项目文件**上传到 GitHub 仓库根目录，提交到 `main` 后会自动编译；到仓库 Actions 页面下载 `FILM-LAB-debug-APK` Artifact。具体步骤见 `手机云端编译说明.md`。

## 构建配置
JDK 17、Android SDK Platform 36、Android Gradle Plugin 8.13.2、Gradle 8.13、CameraX 1.6.2。

## 当前原型限制
- 此 ZIP 是 Android Studio 工程源码和云端构建配置，不是已编译 APK。
- 预览上的色彩叠层只是轻量模拟；完整色彩曲线与 65% 颗粒在按下快门后应用于导出照片。
- 为控制内存峰值，当前照片后处理最长边缩放到约 3200px；相机原始文件并不作为最终胶片文件保留。
- X200 Ultra 的 14/35/85mm 三颗镜头是否可由第三方 CameraX 应用分别枚举/选中，需在手机上验证。系统相机专有影像算法不保证可被第三方 API 调用。
- 这是可运行开发原型，不应视为完成质量验收的正式发布版本。
