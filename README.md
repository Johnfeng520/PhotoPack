# PhotoPack · 镜前相纸

把本地图片摆到 Minecraft 玩家的镜头前，再用「拾光定影」模组的相机拍下来，就能用游戏里「拾光定影」的照片展示本地图片。

支持普通相机和拍立得。只要服务器原本就支持对应的相机，联机时也能拍摄和展示，其它玩家同样可见。最重要的是**PhotoPack 只需装在客户端，服务器不用额外安装。**

## 下载与兼容性

从 [GitHub Releases](https://github.com/Johnfeng520/PhotoPack/releases) 下载 JAR。推荐安装最新版本： [0.2.0](https://github.com/Johnfeng520/PhotoPack/releases/latest)。

| 用途 | 推荐版本 |
| --- | --- |
| 游戏环境 | Minecraft Java 1.21.1、NeoForge 21.1.251、Java 21 |
| 普通相机 | 拾光定影（Exposure）1.9.18 |
| 拍立得 | 拾光定影拓展模组： Exposure: Polaroid 1.1.6 |

## 安装与使用

1. 退出游戏，把 JAR 放进**客户端**的 `mods` 目录。如果装过旧版 PhotoPack，先移除旧 JAR。
2. 启动游戏。PhotoPack 0.1.1 起会在当前游戏目录自动创建 `photopack` 文件夹。PCL 开启版本隔离时，它就会创建在你所安装版本的版本目录中。
3. 把 **PNG 或 JPEG** 放进 `photopack`，进入世界后按 **Alt+P** 打开选图界面。用右上角的「拍照模式」切换 **相机 / 拍立得**，选图后点「摆到镜头前」。默认是拍立得，之后会记住上次选择。
4. 用对应的相机正常取景、按快门。拍完再按 **Alt+P** 收起图片。
Tips:快捷键可在游戏的 **选项 → 控制 → 按键绑定 → PhotoPack 镜前相纸** 中修改。

## 图片、滤镜与联机

- **正方形和长方形尺寸图片都能用。** 成片是正方形，横图裁掉左右、竖图裁掉上下。选图预览里压暗的部分是会被裁掉的区域。
- 图片长边不能超过 **4096 像素**。超过 2048 像素会先降采样；透明 PNG 会叠到深灰底上。不读取子目录。
- PhotoPack 只负责把图片摆进取景区。滤镜、胶卷、相纸和成片处理仍由 Exposure 决定，不是无损导入。PhotoPack 从本地读取选中的图片，不直接发送原文件；照片仍由 Exposure 和服务器正常保存及同步。
- 没有安装 Exposure 的原版服务器不会因此获得相机或照片功能。联机请遵守服务器规则。

## 版本记录

| 版本 | 更新 |
| --- | --- |
| [0.2.0](https://github.com/Johnfeng520/PhotoPack/releases/tag/v0.2.0) | 普通相机 / 拍立得模式切换；记住上次选择。 |
| [0.1.1](https://github.com/Johnfeng520/PhotoPack/releases/tag/v0.1.1) | 启动时自动创建 `photopack`；加入游戏内模组图标。仅支持拍立得尺寸。 |
| [0.1.0-SNAPSHOT](https://github.com/Johnfeng520/PhotoPack/releases/tag/v0.1.0-SNAPSHOT) | 首个拍立得测试版。支持本地选图和长方形居中裁切，首次打开选图时创建图片目录。 |

本仓库发布的 0.1.1 和 0.2.0 使用原创图标，替换了早期私发包的图标。图标可在 Minecraft 主菜单里选中 PhotoPack 查看。PCL 本地模组列表使用它匹配到的线上项目封面，可能仍显示默认方块。

## 从源码构建

离线构建需要 **Python 3.11+**、**JDK 21**，以及已安装好的 Minecraft 1.21.1 / NeoForge 21.1.251 实例。把 `JAVA_HOME` 指向 JDK，`--instance` 指向游戏根目录的 `versions` 下包含该实例 JSON 的文件夹。脚本读取本机 `libraries` 中的依赖，不打包 Minecraft、NeoForge 或 Exposure。

```powershell
python build.py --instance "<游戏目录>/versions/<实例名>" --test
```

JAR 输出到 `release/`。单元测试覆盖取景裁切和图片读取，不会进入任何存档。

## 许可

[All Rights Reserved](LICENSE)。PhotoPack 是独立项目，不是 Minecraft、NeoForge 或 Exposure 的官方组件。
