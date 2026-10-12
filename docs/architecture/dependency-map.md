# Dependency map

```mermaid
flowchart LR
    Host[Host / visual builder] --> Client[java-generator-client]
    Client --> JC[JWebMP client contracts]
    Host --> Generator[java-generator]
    JSON[Frontend component JSON] --> Reader[JWebMP componentClass reader]
    Reader --> Objects[JWebMP component objects]
    Objects --> Generator
    Config[Java annotations / class configuration] --> Generator
    Generator --> Client
    Generator --> Core[JWebMP core]
    Generator --> Jackson[Jackson field access / JSON]
    Plugins[Plugin adapters] --> Client
    Generator -. ServiceLoader .-> Plugins
    Generator --> Sources[Generated Java / optional module-info]
    Sources --> Core
    Sources --> Libraries[Original component/plugin/behavior libraries]
    Sources --> Renderers[Existing HTML / Angular pipeline]
```

Generator output never requires java-generator or java-generator-client. The client has no dependency on core, Angular, WebAwesome, file writing, or the generator. Angular and WebAwesome are test dependencies of the generator, not hard runtime integration requirements.

JSON reconstruction reuses IComponentBase.from and JWebMPJacksonModule. The internal JavaDesign model separates capture from emission; frontend clients use the component JSON path directly.
