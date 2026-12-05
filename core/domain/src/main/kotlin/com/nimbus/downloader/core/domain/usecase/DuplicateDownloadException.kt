package com.nimbus.downloader.core.domain.usecase

class DuplicateDownloadException(val existingId: Long) :
    Exception("Already in your library")
