# Publish and deploy Helpdesk

Run Windows commands in PowerShell at the repository root. Linux commands run on the EC2 host. Commands in this guide are manual. The first main push can publish a package. No push deploys to EC2.

## How the workflows fit together

1. [CI](../.github/workflows/ci.yaml) runs on pushes to main and feature/**, PRs targeting main and manual runs. A feature push with an open PR can produce two checks. New runs cancel stale checks on the same non-main ref. Main runs serialize.
2. Ubuntu verifies the Maven Wrapper build with Temurin 21 and cached Maven dependencies. Open the jacoco artifact's index.html after extracting it. A failed build before the report phase may have no report. Compose builds the existing Dockerfile, waits for MySQL and Spring, checks health and lists tickets. The always-run cleanup removes the runner's disposable volume. A forced runner shutdown can interrupt cleanup.
3. Only successful main pushes and manual main runs pass the tested image archive to publish. The archive expires after one day. Rerun all jobs if it expired. Only publish has packages write. GitHub supplies GITHUB_TOKEN. The lowercase image gets latest and full commit SHA tags. A rerun can replace tags, including latest for an older commit. Record the immutable digest.
4. [Deploy to EC2](../.github/workflows/deploy.yaml) is a separate manual main-only workflow. One production run executes at a time. It copies [production Compose](../compose.prod.yaml) over verified SSH, pulls the selected app, waits for both services and checks Actuator. No source build or AWS API credentials are needed on EC2.

## Initialize and review locally

Install Git for Windows, OpenSSH Client and JDK 21. Configure your Git identity and sign in through Git Credential Manager. Create an empty GitHub repository without starter files. Enable Actions and organization package creation if restricted. Substitute your owner and repository below.

```powershell
$owner = 'YOUR-OWNER'
$repo = 'helpdesk-ticket-system'
git init -b main
git remote add origin "https://github.com/$owner/$repo.git"
git check-ignore -v .env target/example verify.log
git add .gitignore .gitattributes .dockerignore .env.example .mvn mvnw mvnw.cmd pom.xml src Dockerfile compose.yaml README.md
git update-index --chmod=+x mvnw
git ls-files --stage mvnw
git status --short
git diff --cached
```

Expect mode 100755 for mvnw. Inspect all staged files, especially resources. Never stage .env, private keys or real credentials. Ignore patterns cannot protect already tracked files. This sequence establishes the application baseline first. The new README links become active when the next PR merges.

```powershell
git commit -m "Add verified helpdesk API and local Compose setup"
git push -u origin main
git switch -c feature/ci-cd
git add .github/workflows/ci.yaml .github/workflows/deploy.yaml compose.prod.yaml docs/deployment.md
git diff --cached
git commit -m "Verify and publish tested images and support manual EC2 deployment"
git push -u origin feature/ci-cd
```

On GitHub open **Pull requests → New pull request**, base main, compare feature/ci-cd. Review Files changed and create the PR. Check **Actions → CI → verify** and download jacoco. Publishing must be skipped. Review workflow changes carefully before merging. Select **Merge pull request** and confirm. Protect main with review and the verify check for subsequent changes. Restrict who may edit workflows and run deployments.

```powershell
git switch main
git pull --ff-only origin main
```

## Verify GHCR

Open the main CI run summary and save the image reference and digest. For manual CI use **Actions → CI → Run workflow → main**. Check **Packages** under the owner and confirm both tags point to the reported digest. If a package already exists, grant this repository Actions write access in package settings. A public repository makes its CI artifacts accessible to readers. Do not put secrets in the image.

Optional Windows check with Docker Desktop. For private packages log in interactively with a classic PAT limited to read:packages and an account with package access. Skip login for a public package.

```powershell
$image = "ghcr.io/$owner/$repo".ToLowerInvariant()
docker login ghcr.io -u YOUR_GITHUB_USER
docker buildx imagetools inspect "${image}:latest"
docker buildx imagetools inspect "${image}:FULL_COMMIT_SHA"
docker logout ghcr.io
```

## Prepare EC2

Choose Ubuntu Server 24.04 LTS **x86_64** to match the runner image. For a small lab start with 2 GiB RAM and about 20 GiB encrypted gp3 storage. Monitor memory and disk. Create an EC2 key pair for your own administration and store its private key outside this repository. Use a public IPv4 address and a subnet with an internet gateway. Require IMDSv2. No instance IAM role is needed.

- Allow inbound TCP 22 only from your current public IPv4 /32. Add a separate temporary runner /32 during each deployment. Never open SSH to the world. Do not allow inbound 3306 or 8080.
- Allow outbound HTTPS to GitHub, GHCR, Docker and package repositories, plus DNS and distribution update traffic as required.
- Before connecting, obtain the ED25519 host fingerprint from **EC2 → Instance → Monitor and troubleshoot → Get system log** (cloud-init SSH fingerprints) or another trusted console. If unavailable, establish a trusted console path first. Compare the fingerprint at the SSH prompt before accepting. Do not trust an unverified network scan.

```powershell
$ec2 = 'YOUR_EC2_PUBLIC_IPV4'
$admin = "$HOME\.ssh\helpdesk-admin.pem"
ssh -i $admin -o HostKeyAlgorithms=ssh-ed25519 "ubuntu@$ec2"
```

### Install Docker on a fresh Ubuntu host

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl jq openssl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | sudo tee /etc/apt/sources.list.d/docker.list
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker ubuntu
exit
```

Reconnect with the verified SSH command to refresh group membership. Docker group access is root-equivalent. Use a dedicated lab host and protect the deploy key accordingly.

### Configure production on EC2

```bash
docker version
docker compose version
umask 077
mkdir -p ~/helpdesk
cd ~/helpdesk
if [ ! -e .env ]; then
  {
    echo MYSQL_DATABASE=helpdesk
    echo MYSQL_USER=helpdesk_app
    echo "MYSQL_PASSWORD=$(openssl rand -hex 32)"
    echo "MYSQL_ROOT_PASSWORD=$(openssl rand -hex 32)"
    echo APP_PORT=8080
  } > .env
fi
chmod 600 .env
ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
cat /etc/ssh/ssh_host_ed25519_key.pub
```

Keep port 8080 for the health probe. Keep the project name helpdesk-prod and volume mysql_data stable. Back up .env securely. Docker administrators can inspect container environment values. Changing .env alone does not rotate an initialized MySQL user's password.

For private GHCR packages, log in once **as ubuntu** on EC2 using the same read-only package access described above. Paste the token at the password prompt. Docker may store credentials in ~/.docker/config.json without encryption. Restrict file access and rotate the token. A public image requires no login.

```bash
docker login ghcr.io -u YOUR_GITHUB_USER
```

## Configure deployment access

Generate a separate SSH key in PowerShell. Choose an empty passphrase for this unattended key only. Install only its public half. Keep your administrator key separate.

```powershell
$deploy = "$HOME\.ssh\helpdesk-actions"
ssh-keygen -t ed25519 -f $deploy -C helpdesk-actions
$pub = (Get-Content "$deploy.pub" -Raw).Trim()
ssh -i $admin "ubuntu@$ec2" "umask 077 && echo 'restrict $pub' >> ~/.ssh/authorized_keys"
ssh -i $deploy -o BatchMode=yes "ubuntu@$ec2" 'docker compose version'
```

In **Settings → Environments**, create production. Restrict deployment branches to main only and require approval where available. Configure these environment secrets before running deploy. An in-workflow branch check alone cannot protect against an edited workflow on an untrusted branch.

| Secret | Value |
|---|---|
| EC2_HOST | Public IPv4 only, no protocol, username or port |
| EC2_SSH_KEY | Complete multiline private helpdesk-actions key including boundary lines |
| EC2_KNOWN_HOSTS | One line formatted as `PUBLIC_IPV4 ssh-ed25519 BASE64_HOST_PUBLIC_KEY` from the verified EC2 host key above |

GitHub supplies GITHUB_TOKEN automatically for publication. Database passwords and any private registry read token stay on EC2. If the IP changes after stop/start, verify identity again and update both host secrets.

## Deploy and verify

1. Save the previous known-good digest. Back up the database before an upgrade. Open **Actions → Deploy to EC2 → Run workflow**, select main, enter just a full SHA tag or `sha256:` followed by 64 lowercase hex digits. Prefer a digest. Approve the environment if prompted.
2. Watch the SSH step live. Copy the runner IPv4 /32 from its notice into a temporary inbound TCP 22 rule on the instance security group. The workflow retries 40 times at 10-second intervals plus connection time. Initial timeouts are expected. If the egress address changes, rerun and use the new notice. Never disable host-key checking.
3. Remove the runner rule immediately after success, cancellation or failure. Check the workflow summary and the following Linux commands.

```bash
cd ~/helpdesk
docker compose --env-file .env --env-file image.env -f compose.prod.yaml ps
curl -fsS http://127.0.0.1:8080/actuator/health
curl -fsS http://127.0.0.1:8080/api/tickets
```

From Windows, use your admin key for a tunnel. Keep this terminal open.

```powershell
ssh -i $admin -N -L 127.0.0.1:18080:127.0.0.1:8080 "ubuntu@$ec2"
```

In another PowerShell terminal expect UP and a ticket list. Use the [README samples](../README.md) with port 18080 for CRUD.

```powershell
Invoke-RestMethod http://127.0.0.1:18080/actuator/health
Invoke-RestMethod http://127.0.0.1:18080/api/tickets
```

## Failure and rollback

A failed rollout can leave the new container unhealthy. There is no automatic rollback or zero-downtime guarantee. On EC2 inspect locally and redact sensitive log values before sharing.

```bash
cd ~/helpdesk
docker ps -a --filter label=com.docker.compose.project=helpdesk-prod
docker logs --tail 80 helpdesk-prod-app-1
docker logs --tail 80 helpdesk-prod-mysql-1
df -h
```

Check GHCR access, disk, memory, .env and SSH fingerprints. The last healthy selection is recorded in image.env. A failed candidate can remain in candidate.yaml. Rerun **Deploy to EC2** from main with the previous working SHA tag or digest and repeat the temporary SSH and health checks. This uses current production Compose. If configuration changed incompatibly, restore the reviewed configuration too. Hibernate updates schemas at startup. Image rollback cannot undo schema or data changes. Keep tested off-host backups.

## Costs and cleanup

Check regional [EC2 pricing](https://aws.amazon.com/ec2/pricing/on-demand/), EBS, public IPv4, snapshots, transfer and GitHub Actions or package usage. Set a budget alert. Stopping the instance leaves storage charges and may change its public IP. Stop the stack on EC2 while preserving the named volume with:

```bash
cd ~/helpdesk
docker compose --env-file .env --env-file image.env -f compose.prod.yaml down
```

Avoid down -v. A Docker volume survives container replacement but can be lost when the backing EBS volume is deleted. Before retiring the lab export and verify backups, revoke tokens, remove the deploy public key and environment secrets, terminate the instance and review remaining volumes, snapshots, public addresses, security groups and GHCR packages. Retain rollback images until no longer needed.

## References

[Docker on Ubuntu](https://docs.docker.com/engine/install/ubuntu/) · [GHCR authentication](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry) · [EC2 SSH prerequisites](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/connection-prereqs.html) · [GitHub-hosted runners](https://docs.github.com/en/actions/reference/runners/github-hosted-runners)

