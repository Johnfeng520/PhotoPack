# PhotoPack · 镜前相纸

这是 `0.1.0-SNAPSHOT` 的历史源码，只适配拍立得取景尺寸。推荐查看 [最新版使用说明](https://github.com/Johnfeng520/PhotoPack#readme) 和 [Releases](https://github.com/Johnfeng520/PhotoPack/releases)。

支持 Minecraft Java 1.21.1 / NeoForge 21.1.251 / Java 21，配合 Exposure 1.9.18 和 Exposure: Polaroid 1.1.6 使用。客户端安装，服务器不用安装 PhotoPack。

首次打开选图界面时会创建 `photopack` 文件夹。把 PNG 或 JPEG 放入目录，进世界后按 **Alt+P** 打开选图。

## 预计构建环境

Python 3.11+、JDK 21 和上述版本的已安装实例。设置 `JAVA_HOME` 后运行：

```powershell
python build.py --instance "<游戏目录>/versions/<实例名>" --test
```

[All Rights Reserved](LICENSE)
