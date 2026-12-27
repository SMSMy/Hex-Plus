if(NOT DEFINED SRC OR NOT DEFINED COMMIT)
    message(FATAL_ERROR "fetch-tinyasr.cmake requires -DSRC=<dir> and -DCOMMIT=<sha>")
endif()

find_program(GIT_EXECUTABLE git REQUIRED)

if(EXISTS "${SRC}/Cargo.toml" AND EXISTS "${SRC}/.git")
    execute_process(
        COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" rev-parse HEAD
        OUTPUT_VARIABLE HEAD_REF
        OUTPUT_STRIP_TRAILING_WHITESPACE
        RESULT_VARIABLE RC
    )
    if(RC EQUAL 0 AND HEAD_REF STREQUAL COMMIT)
        message(STATUS "tinyasr source already checked out at ${COMMIT}")
        return()
    endif()
endif()

file(MAKE_DIRECTORY "${SRC}")

if(NOT EXISTS "${SRC}/.git")
    execute_process(COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" init -q COMMAND_ERROR_IS_FATAL ANY)
    execute_process(
        COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" remote add origin https://github.com/dkaraush/tinyasr.git
        COMMAND_ERROR_IS_FATAL ANY
    )
else()
    execute_process(
        COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" remote set-url origin https://github.com/dkaraush/tinyasr.git
        COMMAND_ERROR_IS_FATAL ANY
    )
endif()

execute_process(
    COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" sparse-checkout init --cone
    COMMAND_ERROR_IS_FATAL ANY
)
execute_process(
    COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" sparse-checkout set src include
    COMMAND_ERROR_IS_FATAL ANY
)
execute_process(
    COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" fetch --depth=1 --filter=blob:none origin ${COMMIT}
    COMMAND_ERROR_IS_FATAL ANY
)
execute_process(
    COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" checkout --force FETCH_HEAD
    COMMAND_ERROR_IS_FATAL ANY
)
execute_process(
    COMMAND "${GIT_EXECUTABLE}" -C "${SRC}" rev-parse HEAD
    OUTPUT_VARIABLE HEAD_REF
    OUTPUT_STRIP_TRAILING_WHITESPACE
    COMMAND_ERROR_IS_FATAL ANY
)
if(NOT HEAD_REF STREQUAL COMMIT)
    message(FATAL_ERROR "tinyasr revision mismatch: expected ${COMMIT}, got ${HEAD_REF}")
endif()
