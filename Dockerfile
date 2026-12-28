# STAGE 1: Build ffmpeg
# solo audio y MP3: el paquete de la distribución arrastra cientos de MB de códecs de vídeo y drivers
FROM ubuntu:24.04 AS ffmpeg

ARG FFMPEG_VERSION=8.1.4
ARG FFMPEG_SHA256=accaca88bdcfa2ee534ab8fbd49c8d6ec204067f203e4113e02dc9c8cb8446b0

RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl gcc libc6-dev libmp3lame-dev make nasm && rm -rf /var/lib/apt/lists/*

WORKDIR /ffmpeg

RUN curl -fsSL "https://github.com/FFmpeg/FFmpeg/archive/refs/tags/n${FFMPEG_VERSION}.tar.gz" -o ffmpeg.tar.gz \
    && echo "${FFMPEG_SHA256}  ffmpeg.tar.gz" | sha256sum -c - \
    && tar -xzf ffmpeg.tar.gz --strip-components=1

# estático, para que funcione en Alpine. Si AudioClipper usa otro filtro o formato, hay que añadirlo aquí
RUN ./configure \
        --disable-everything --disable-autodetect --disable-network --disable-doc --disable-debug \
        --disable-ffplay --disable-ffprobe \
        --enable-libmp3lame --extra-ldflags=-static --extra-libs=-lm \
        --enable-protocol=file \
        --enable-demuxer=aac,flac,matroska,mov,mp3,ogg,wav \
        --enable-parser=aac,flac,mpegaudio,opus,vorbis \
        --enable-decoder=aac,flac,mp3float,opus,pcm_s16le,pcm_s24le,vorbis \
        --enable-filter=afade,aformat,aresample,atrim,silenceremove \
        --enable-encoder=libmp3lame --enable-muxer=mp3 \
    && make -j"$(nproc)" ffmpeg

# STAGE 2: Build app
FROM eclipse-temurin:21-jdk AS builder

# set working directory
WORKDIR /app

# copy application files
COPY mvnw .
COPY .mvn .mvn
COPY pom.xml .

RUN chmod +x mvnw

RUN ./mvnw dependency:go-offline

COPY src src
# build application with maven:
RUN ./mvnw clean package -DskipTests

# las dependencias van aparte del código: un cambio en src no vuelve a subirlas
RUN java -Djarmode=tools -jar target/*.jar extract --layers --application-filename app.jar --destination extracted

# STAGE 3: Run app
FROM eclipse-temurin:21-jre-alpine

# set working directory
WORKDIR /app

# ffmpeg recorta los openings de los juegos
COPY --from=ffmpeg /ffmpeg/ffmpeg /usr/local/bin/ffmpeg

# copy the extracted app from the builder stage, from what changes least to what changes most
COPY --from=builder /app/extracted/dependencies/ ./
COPY --from=builder /app/extracted/snapshot-dependencies/ ./
COPY --from=builder /app/extracted/application/ ./

# expose port
EXPOSE 8080

# run the application
ENTRYPOINT ["java", "-jar", "app.jar"]
