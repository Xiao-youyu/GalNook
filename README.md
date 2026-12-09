# GalNook

一款主要通过 NextMoe 源获取各式 Galgame 的 APP，支持查看游戏介绍、评分、攻略、角色等，且支持通过获取资源站进行游戏下载。

## 应用功能

- [X] 热门推荐
- [X] 游戏画廊
- [X] 游戏攻略
- [X] 角色表情包
- [X] 会社搜索
- [X] 多平台评分
- [X] 资源站索引
- [X] 局域网推送
- [ ] 以图搜游

## 线路获取

由于开源代码里不含任何线路，因此需自行收集线路。

* 游戏信息获取：[NextMoe](https://developer.nextmoe.dev/)
* 资源站索引：[SearchGal](https://www.searchgal.top/)
* 信息补齐：[Bangumil](https://bangumi.tv/)

## 路线填写

* AI Anget：将本项目和收集到的线路发送给您的AI进行处理并编译

* 安卓线路填写：找到NextMoe.kt/文件，在文件里找两个被清空的值：默认接口地址（DEFAULT_BASE 之类）和 ApiKey，把你的 NextMoe 服务地址和密钥填进去

* Windows线路填写：找到NextMoeClient.cs，改里面的 DefaultBase 和 ApiKey 两处

* 资源站获取：编译后均可在应用内的设置填写

## 特别鸣谢

* API提供：[鲲Galgame](https://www.kungal.com/)
* 软件推广：[风风green_official](https://b23.tv/MMJjfxG)
* 和所有对应用提交意见的用户！
* 参与的AI：DeepSeek、GLM

